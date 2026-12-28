#!/usr/bin/env bash
# ==============================================================================
# Déploiement en 1 commande sur KillerCoda (Ubuntu Playground) ou toute VM Linux
# Usage sur KillerCoda :
#   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
#   cd skillswap-4das6-g5
#   bash Backend/skill-service/deploy/cloud/deploy-killercoda.sh
# ==============================================================================
set -euo pipefail

COMPOSE_FILE="Backend/skill-service/deploy/cloud/docker-compose.cloud.yml"

echo "=== [1/4] Vérification de Docker & Docker Compose ==="
docker --version
docker compose version

echo "=== [2/4] Build & lancement de la stack Cloud (MySQL + skill-service + Prometheus + Grafana) ==="
docker compose -f "$COMPOSE_FILE" up -d --build

echo "=== [3/4] Attente du démarrage de skill-service (http://localhost:8082/actuator/health) ==="
for i in $(seq 1 40); do
  if curl -fsS http://127.0.0.1:8082/actuator/health | grep -q '"UP"'; then
    echo "skill-service est UP !"
    break
  fi
  echo "  ... démarrage en cours ($i/40)"
  sleep 3
done

echo "=== [4/4] Tests de fumée (Smoke Tests Cloud) ==="
echo -n "1. Health Actuator : "
curl -fsS http://127.0.0.1:8082/actuator/health | grep -o '"status":"UP"' | head -n 1

echo -n "2. Catalogue public (/api/skills) : "
curl -fsS "http://127.0.0.1:8082/api/skills?size=3" | grep -q "Spring Boot" && echo "OK (Spring Boot présent)"

echo -n "3. Market Radar (/api/skills/market-radar) : "
curl -fsS http://127.0.0.1:8082/api/skills/market-radar | grep -q "totalSkillsAnalyzed" && echo "OK"

echo -n "4. Sécurité JWT sans token (/api/user-skills/me) : HTTP "
CODE=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8082/api/user-skills/me)
echo "$CODE (attendu: 401)"
test "$CODE" = "401"

echo -n "5. Swagger OpenAPI + Bearer JWT : "
curl -fsS http://127.0.0.1:8082/v3/api-docs | grep -q "bearerAuth" && echo "OK (bearerAuth activé)"

echo -n "6. Métriques Prometheus custom : "
curl -fsS http://127.0.0.1:8082/actuator/prometheus | grep -E '^skillswap_catalog_skills '

echo ""
echo "=========================================================================="
echo "  DÉPLOIEMENT CLOUD RÉUSSI !"
echo "  Dans KillerCoda : menu Traffic / Ports (haut droite) -> saisir le port :"
echo "    - 8082  -> Swagger UI : /swagger-ui.html  |  API : /api/skills"
echo "    - 3000  -> Grafana    (admin / admin)     |  Dashboard SkillSwap auto"
echo "    - 9090  -> Prometheus (/targets)"
echo "=========================================================================="
