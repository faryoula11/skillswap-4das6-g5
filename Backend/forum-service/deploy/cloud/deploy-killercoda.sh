#!/usr/bin/env bash
# ==============================================================================
# Déploiement de forum-service en 1 commande sur KillerCoda (Ubuntu Playground)
# ou sur toute VM Linux avec Docker (ex. AWS EC2).
# Usage :
#   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
#   cd skillswap-4das6-g5
#   bash Backend/forum-service/deploy/cloud/deploy-killercoda.sh
# ==============================================================================
set -euo pipefail

COMPOSE_FILE="Backend/forum-service/deploy/cloud/docker-compose.cloud.yml"
BASE="http://127.0.0.1:8086"

echo "=== [1/4] Vérification de Docker & Docker Compose ==="
docker --version
docker compose version

echo "=== [2/4] Build & lancement (MySQL + Config Server + forum-service + Prometheus + Grafana) ==="
docker compose -f "$COMPOSE_FILE" up -d --build

echo "=== [3/4] Attente du démarrage de forum-service ($BASE/actuator/health) ==="
for i in $(seq 1 60); do
  if curl -fsS "$BASE/actuator/health" 2>/dev/null | grep -q '"UP"'; then
    echo "forum-service est UP !"
    break
  fi
  echo "  ... démarrage en cours ($i/60)"
  sleep 3
done

echo "=== [4/4] Tests de fumée (Smoke Tests Cloud) ==="
echo -n "1. Health Actuator : "
curl -fsS "$BASE/actuator/health" | grep -o '"status":"UP"' | head -n 1

echo -n "2. Lecture publique des sujets (/api/forum/topics) : "
curl -fsS "$BASE/api/forum/topics" | grep '"content"' > /dev/null && echo "OK"

echo -n "3. Règles lues dans le Config Server (/api/forum/rules) : "
curl -fsS "$BASE/api/forum/rules"; echo

echo -n "4. Sécurité JWT : poser une question sans token -> HTTP "
CODE=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
  -d '{"title":"Test cloud","content":"Question sans connexion"}' "$BASE/api/forum/topics")
echo "$CODE (attendu: 401)"
test "$CODE" = "401"

echo -n "5. Swagger OpenAPI : "
curl -fsS "$BASE/v3/api-docs" | grep "/api/forum/topics" > /dev/null && echo "OK"

echo "6. Métriques métier Prometheus :"
curl -fsS "$BASE/actuator/prometheus" | grep -E '^forum_(topics|reports)_'

echo ""
echo "=========================================================================="
echo "  DÉPLOIEMENT CLOUD RÉUSSI !"
echo "  Dans KillerCoda : menu Traffic / Ports (en haut à droite) -> saisir le port :"
echo "    - 8086 -> Swagger UI : /swagger-ui.html  |  API : /api/forum/topics"
echo "    - 3000 -> Grafana (admin / admin)        |  tableau « Forum SkillSwap »"
echo "    - 9090 -> Prometheus (/targets)"
echo "  Démo du refresh de configuration :"
echo "    bash Backend/forum-service/deploy/cloud/demo-refresh.sh 30"
echo "=========================================================================="
