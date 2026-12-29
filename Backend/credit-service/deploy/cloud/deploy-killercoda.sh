#!/usr/bin/env bash
# ==============================================================================
# Déploiement cloud de credit-service (MS4) en 1 commande
# Sur KillerCoda (Ubuntu Playground : https://killercoda.com/playgrounds/scenario/ubuntu)
# ou sur toute VM Linux avec Docker (AWS EC2, Azure…).
#
#   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
#   cd skillswap-4das6-g5
#   bash Backend/credit-service/deploy/cloud/deploy-killercoda.sh
# ==============================================================================
set -euo pipefail

COMPOSE_FILE="Backend/credit-service/deploy/cloud/docker-compose.cloud.yml"
BASE="http://127.0.0.1:8084"

if [ ! -f "$COMPOSE_FILE" ]; then
  echo "Lancer ce script depuis la racine du dépôt skillswap-4das6-g5" >&2
  exit 1
fi

echo "=== [1/4] Vérification de Docker & Docker Compose ==="
docker --version
docker compose version

echo "=== [2/4] Build & lancement (MySQL + credit-service + Prometheus + Grafana) ==="
docker compose -f "$COMPOSE_FILE" up -d --build

echo "=== [3/4] Attente du démarrage de credit-service ($BASE/actuator/health) ==="
for i in $(seq 1 60); do
  if curl -fsS "$BASE/actuator/health" 2>/dev/null | grep -q '"UP"'; then
    echo "credit-service est UP !"
    break
  fi
  if [ "$i" = "60" ]; then
    echo "credit-service ne répond pas : docker compose -f $COMPOSE_FILE logs credit-service" >&2
    exit 1
  fi
  echo "  ... démarrage en cours ($i/60)"
  sleep 5
done

echo "=== [4/4] Tests de fumée ==="
echo -n "1. Santé (/actuator/health) : "
curl -fsS "$BASE/actuator/health" | grep -o '"status":"UP"' | head -n 1

echo -n "2. Infos de déploiement (/actuator/info) : "
curl -fsS "$BASE/actuator/info"; echo

echo -n "3. Sécurité JWT sans jeton (/api/credits/me) : HTTP "
CODE=$(curl -s -o /dev/null -w '%{http_code}' "$BASE/api/credits/me")
echo "$CODE (attendu : 401)"
test "$CODE" = "401"

echo -n "4. Swagger OpenAPI + schéma bearer : "
curl -fsS "$BASE/v3/api-docs" | grep -q "bearerAuth" && echo "OK"

echo -n "5. Base MySQL utilisée : "
docker exec credit-cloud-mysql mysql -uroot -p"${MYSQL_ROOT_PASSWORD:-root}" -N -e \
  "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='credit_db';" 2>/dev/null \
  | xargs -I{} echo "{} tables dans credit_db"

echo "6. Métriques métier Prometheus :"
curl -fsS "$BASE/actuator/prometheus" | grep -E '^skillswap_credit_(wallets|balance|holds)'

echo ""
echo "=========================================================================="
echo "  DÉPLOIEMENT CLOUD RÉUSSI !"
echo "  KillerCoda : menu Traffic / Ports (en haut à droite) -> saisir le port :"
echo "    - 8084 -> Swagger UI : /swagger-ui.html"
echo "    - 3000 -> Grafana (admin / admin) : tableau « Credit Service »"
echo "    - 9090 -> Prometheus : /targets"
echo "  AWS EC2 : ouvrir les ports 8084, 3000, 9090 dans le groupe de sécurité,"
echo "            puis http://<IP-publique>:8084/swagger-ui.html"
echo "  Arrêt : docker compose -f $COMPOSE_FILE down -v"
echo "=========================================================================="
