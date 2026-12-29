#!/usr/bin/env bash
# Genere de l'activite pour remplir le dashboard : quiz, tentatives, puis panne d'exchange-service.
# Usage : bash trafic.sh [adresse de learning-service]
set -euo pipefail
U="${1:-http://localhost:8081}"

appel() { # utilisateur methode chemin [json]
  curl -s -w '\n%{http_code}' -X "$2" "$U$3" -H "X-User-Id: $1" -H 'Content-Type: application/json' ${4:+-d "$4"}
}
premier() { sed -n "s/.*\"$1\":\[{\"id\":\([0-9]*\).*/\1/p" | head -1; }

quiz="$(appel formateur POST /api/quizzes '{"skillId":10,"title":"Quiz monitoring","passingScore":70}' | sed -n 's/^{"id":\([0-9]*\).*/\1/p')"
appel formateur POST "/api/quizzes/$quiz/questions" \
  '{"content":"Que signifie JVM ?","points":1,"options":[{"label":"Java Virtual Machine","correct":true},{"label":"Java Visual Mode","correct":false}]}' >/dev/null
publie="$(appel formateur PATCH "/api/quizzes/$quiz/publish")"
question="$(premier questions <<<"$publie")"
bonne="$(premier options <<<"$publie")"
[ -n "$quiz" ] && [ -n "$question" ] && [ -n "$bonne" ] || { echo "ERREUR : quiz non cree"; exit 1; }

echo "Quiz $quiz : 10 apprenants, 7 reussissent et 3 echouent"
for i in $(seq 1 10); do
  option=$bonne; [ "$i" -gt 7 ] && option=$((bonne + 1))
  appel "apprenant-$quiz-$i" POST "/api/quizzes/$quiz/attempts" \
    "{\"answers\":[{\"questionId\":$question,\"selectedOptionIds\":[$option]}]}" | tail -1; echo
  sleep 0.3
done | sort | uniq -c

echo "exchange-service est arrete : 8 tentatives liees a un echange (409), le circuit s'ouvre"
for i in $(seq 1 8); do
  appel "apprenant-$quiz-panne" POST "/api/quizzes/$quiz/attempts" \
    "{\"exchangeId\":1,\"answers\":[{\"questionId\":$question,\"selectedOptionIds\":[$bonne]}]}" | tail -1; echo
done | sort | uniq -c
