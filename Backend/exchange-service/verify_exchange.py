"""Contrôle MS3 local en lecture seule. Python 3.9+, sans dépendances."""
import argparse
import getpass
import json
import re
import sys
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--eureka', type=int, default=8761, help='Port publié par Eureka')
parser.add_argument('--roles', action='store_true', help='Demander deux JWT en saisie masquée')
parser.add_argument('--monitoring', action='store_true', help='Vérifier la cible Prometheus')
options = parser.parse_args()
errors = []


def check(name, valid):
    if not valid:
        errors.append(name)
    print(('OK    ' if valid else 'ECHEC ') + name)


def read(path, expected=200, port=8090, token=''):
    headers = {'Accept': 'application/json'}
    if token:
        headers['Authorization'] = 'Bearer ' + token
    req = Request(f'http://127.0.0.1:{port}{path}', headers=headers)
    try:
        with urlopen(req, timeout=8) as response:
            status, body = response.status, response.read()
    except HTTPError as exc:
        status, body = exc.code, b''
    except (URLError, TimeoutError, OSError):
        check(f'{port}{path} inaccessible', False)
        return {}
    check(f'{port}{path} HTTP {status} (attendu {expected})', status == expected)
    if body and expected == 200 and status == 200:
        try:
            return json.loads(body)
        except ValueError:
            check(f'{path} réponse JSON', False)
    return {}


spec = read('/exchange/v3/api-docs')
check('Bearer documenté', spec.get('components', {}).get('securitySchemes', {})
      .get('bearerAuth', {}).get('scheme') == 'bearer')
contract = {(m.upper(), path) for path, ops in spec.get('paths', {}).items()
            for m in ops if m in ('get', 'post', 'put', 'patch', 'delete')}
collection = Path(__file__).resolve().parents[2] / 'Documentation/MS3-Exchange.postman_collection.json'
requests = json.loads(collection.read_text(encoding='utf-8'))['item']
covered = set()
for folder in requests:
    for item in folder['item']:
        request = item['request']
        raw = request['url'].split('?')[0]
        if not raw.startswith('{{gatewayUrl}}/api/'):
            check('URL hors Gateway', False)
        path = re.sub(r'\{\{\w+\}\}', '{id}', raw.removeprefix('{{gatewayUrl}}'))
        covered.add((request['method'], path.replace('/exchange/{id}', '/exchange/{exchangeId}')))
check(f'Postman couvre les {len(contract)} opérations OpenAPI', bool(contract) and covered == contract)
for diff in sorted(covered ^ contract):
    print('Écart', *diff)
read('/api/exchanges/my', 401)
read('/api/exchanges/admin/statistics', 401)
registry = read('/eureka/apps/EXCHANGE-SERVICE', port=options.eureka)
instances = registry.get('application', {}).get('instance', [])
if isinstance(instances, dict):
    instances = [instances]
check('Eureka EXCHANGE-SERVICE UP', any(i.get('status') == 'UP' for i in instances))
if options.roles:
    if not sys.stdin.isatty():
        sys.exit('Terminal interactif requis pour les JWT')
    user = getpass.getpass('JWT USER sans ADMIN, sans préfixe Bearer : ').strip()
    read('/api/exchanges/my', token=user)
    read('/api/exchanges/admin/statistics', 403, token=user)
    admin = getpass.getpass('JWT ADMIN sans préfixe Bearer : ').strip()
    read('/api/exchanges/admin/statistics', token=admin)
if options.monitoring:
    result = read('/api/v1/query?query=up%7Bjob%3D%22exchange-service%22%7D', port=9090)
    targets = result.get('data', {}).get('result', [])
    check('Prometheus collecte Exchange', bool(targets) and all(t['value'][1] == '1' for t in targets))
sys.exit(1 if errors else 0)
