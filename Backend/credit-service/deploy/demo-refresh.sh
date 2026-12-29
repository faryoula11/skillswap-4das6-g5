#!/usr/bin/env bash
# ==============================================================================
# Démo « refresh Config Server » de credit-service (avec docker compose lancé).
# Change le bonus de bienvenue dans le Config Server, puis demande à credit-service
# de relire sa configuration SANS redémarrer.
#
# Usage (depuis la racine du dépôt, Git Bash sous Windows) :
#   bash Backend/credit-service/deploy/demo-refresh.sh 5      # bonus -> 5 crédits
#   bash Backend/credit-service/deploy/demo-refresh.sh 3      # retour à 3
# ==============================================================================
set -euo pipefail

NEW_VALUE="${1:-5}"
CONFIG_FILE="Backend/config-server/src/main/resources/config/credit-service.yml"
CREDIT="${CREDIT_URL:-http://127.0.0.1:8084}"
CONFIG="${CONFIG_URL:-http://127.0.0.1:8888}"
KEYCLOAK="${KEYCLOAK_URL:-http://localhost:8180}"
ADMIN_USER="${ADMIN_USER:-molka}"
ADMIN_PASSWORD="${ADMIN_PASSWORD:-molka123}"

echo "0. Jeton Keycloak de l'administrateur ($ADMIN_USER)"
TOKEN=$(curl -fsS -X POST "$KEYCLOAK/realms/skillswap/protocol/openid-connect/token" \
  -d grant_type=password -d client_id=skillswap-frontend \
  -d "username=$ADMIN_USER" -d "password=$ADMIN_PASSWORD" \
  | sed -E 's/.*"access_token":"([^"]+)".*/\1/')
AUTH="Authorization: Bearer $TOKEN"

echo "1. Règles actuelles vues par credit-service :"
curl -fsS -H "$AUTH" "$CREDIT/api/credits/welcome"; echo

echo "2. Modification dans le Config Server : welcome-bonus -> $NEW_VALUE"
sed -i -E "s/^(  welcome-bonus:)[[:space:]]*[0-9.]+/\1 $NEW_VALUE/" "$CONFIG_FILE"
grep "welcome-bonus" "$CONFIG_FILE"

echo "3. Le Config Server sert déjà la nouvelle valeur :"
curl -fsS "$CONFIG/credit-service/mysql" | grep -o '"credit.welcome-bonus":[0-9.]*' | head -n 1

echo "4. credit-service garde l'ancienne valeur tant qu'on ne fait pas de refresh :"
curl -fsS -H "$AUTH" "$CREDIT/api/credits/welcome"; echo

echo "5. POST /actuator/refresh (rôle ADMIN) :"
curl -fsS -X POST -H "$AUTH" "$CREDIT/actuator/refresh"; echo

echo "6. Nouveau bonus appliqué, sans redémarrage (les prochains portefeuilles le recevront) :"
curl -fsS -H "$AUTH" "$CREDIT/api/credits/welcome"; echo

echo "Sans jeton, le refresh est refusé :"
curl -s -o /dev/null -w "POST /actuator/refresh sans jeton -> HTTP %{http_code}\n" -X POST "$CREDIT/actuator/refresh"
echo "Pour revenir à 3 : bash $0 3"
