#!/usr/bin/env bash
# ==============================================================================
# Démo « refresh Config Server » de forum-service (sur PC ou dans le cloud).
# Change la longueur minimale d'une réponse dans le Config Server, puis demande
# à forum-service de relire sa configuration SANS redémarrer.
# Usage : bash Backend/forum-service/deploy/cloud/demo-refresh.sh 30
#         (lancer depuis la racine du dépôt ; 30 = nouvelle valeur, 10 par défaut)
# ==============================================================================
set -euo pipefail

NEW_VALUE="${1:-30}"
CONFIG_FILE="Backend/config-server/src/main/resources/config/forum-service.yml"
FORUM="${FORUM_URL:-http://127.0.0.1:8086}"
CONFIG="${CONFIG_URL:-http://127.0.0.1:8888}"

echo "1. Règle actuelle vue par forum-service :"
curl -fsS "$FORUM/api/forum/rules"; echo

echo "2. Modification dans le Config Server : min-answer-length -> $NEW_VALUE"
sed -i -E "s/(min-answer-length:)[[:space:]]*[0-9]+/\1 $NEW_VALUE/" "$CONFIG_FILE"
grep "min-answer-length" "$CONFIG_FILE"

echo "3. Le Config Server sert déjà la nouvelle valeur :"
curl -fsS "$CONFIG/forum-service/default" | grep -o '"forum.rules.min-answer-length":[0-9]*'

echo "4. forum-service garde l'ancienne valeur tant qu'on ne fait pas de refresh :"
curl -fsS "$FORUM/api/forum/rules"; echo

echo "5. POST /actuator/refresh (propriétés rechargées) :"
curl -fsS -X POST "$FORUM/actuator/refresh"; echo

echo "6. Nouvelle règle appliquée, sans redémarrage :"
curl -fsS "$FORUM/api/forum/rules"; echo
echo "Pour revenir à 10 : bash $0 10"
