#!/usr/bin/env bash
# Demonstration Kubernetes de learning-service : deploiement, repartition de charge, tolerance aux pannes.
# Usage : bash k8s/demo.sh {tout|image|deployer|charge|panne|base|nettoyer}
set -euo pipefail

DIR="$(cd "$(dirname "$0")" && pwd)"
NS=learning
IMAGE=docker.io/library/learning-service:k8s
k() { kubectl -n "$NS" "$@"; }
titre() { printf '\n=== %s ===\n' "$*"; }
erreur() { echo "ERREUR : $*" >&2; exit 1; }

url() {
  echo "http://$(kubectl get nodes -o jsonpath='{.items[0].status.addresses[?(@.type=="InternalIP")].address}'):30081"
}
pod_qui_repond() { curl -fsS --max-time 5 "$1/actuator/info" | sed -n 's/.*"pod":{"name":"\([^"]*\)".*/\1/p'; }
pods() { k get pods -l app=learning-service -o wide; }

image() {
  titre "Construire l'image et la charger dans le cluster"
  local outil="" o
  for o in docker podman nerdctl; do
    if command -v "$o" >/dev/null && "$o" info >/dev/null 2>&1; then outil=$o; break; fi
  done
  [ -n "$outil" ] || erreur "il faut docker, podman ou nerdctl (ex : apt-get update && apt-get install -y podman)"
  "$outil" build -t "$IMAGE" "$DIR/.."

  local contexte archive noeud
  contexte="$(kubectl config current-context)"
  if [[ "$contexte" == kind-* ]]; then
    kind load docker-image "$IMAGE" --name "${contexte#kind-}"
    return
  fi
  # Cluster kubeadm (KillerCoda) : importer l'image dans containerd, sur chaque noeud
  archive="$(mktemp -d)/learning-service.tar"
  "$outil" save -o "$archive" "$IMAGE"
  for noeud in $(kubectl get nodes -o jsonpath='{.items[*].metadata.name}'); do
    echo "Import sur $noeud"
    if [ "$noeud" = "$(hostname)" ]; then
      ctr -n k8s.io images import "$archive"
    else
      ssh -o StrictHostKeyChecking=accept-new "$noeud" 'ctr -n k8s.io images import -' < "$archive"
    fi
  done
  rm -f "$archive"
}

deployer() {
  titre "Deployer PostgreSQL et learning-service"
  [ -n "$(kubectl get storageclass -o name)" ] || erreur "aucune StorageClass : le volume de la base ne peut pas etre cree"
  kubectl create namespace "$NS" --dry-run=client -o yaml | kubectl apply -f -
  if ! k get secret learning-db >/dev/null 2>&1; then
    k create secret generic learning-db --from-literal=password="$(head -c 18 /dev/urandom | od -An -tx1 | tr -d ' \n')"
  fi
  k apply -f "$DIR/postgres.yaml"
  k rollout status deployment/learning-db --timeout=240s
  k apply -f "$DIR/learning-service.yaml"
  k rollout status deployment/learning-service --timeout=360s
  titre "Passer a 2 instances"
  k scale deployment/learning-service --replicas=2
  k rollout status deployment/learning-service --timeout=360s
  pods
  echo "Swagger : $(url)/swagger-ui.html"
}

charge() {
  titre "Repartition de charge et donnees partagees"
  local u id i noms="" p code
  u="$(url)"
  id="$(curl -fsS -X POST "$u/api/quizzes" -H 'X-User-Id: demo' -H 'Content-Type: application/json' \
    -d '{"skillId":10,"title":"Quiz Kubernetes","passingScore":70}' | sed -n 's/^{"id":\([0-9]*\).*/\1/p')"
  [ -n "$id" ] || erreur "quiz non cree"
  echo "Quiz $id cree par une instance, lu ensuite 20 fois :"
  for i in $(seq 1 20); do
    code="$(curl -s -o /dev/null -w '%{http_code}' --max-time 5 -H 'X-User-Id: demo' "$u/api/quizzes/$id")"
    [ "$code" = 200 ] || erreur "lecture $i du quiz $id : HTTP $code"
    p="$(pod_qui_repond "$u")"; noms+="$p"$'\n'
  done
  curl -fsS "$u/api/quizzes?skillId=10" >/dev/null
  echo "20 lectures sur 20 : HTTP 200. Instances qui repondent :"
  printf '%s' "$noms" | sort | uniq -c
  [ "$(printf '%s' "$noms" | sort -u | wc -l)" -ge 2 ] || erreur "une seule instance a repondu"
}

panne() {
  titre "Supprimer une instance pendant que des requetes arrivent"
  local u victime ok=0 ko=0 fin
  u="$(url)"
  victime="$(k get pods -l app=learning-service -o jsonpath='{.items[0].metadata.name}')"
  echo "Pod supprime : $victime"
  k delete pod "$victime" --wait=false
  fin=$((SECONDS + 30))
  while [ $SECONDS -lt $fin ]; do
    if curl -fs --max-time 5 -o /dev/null "$u/api/badges"; then ok=$((ok + 1)); else ko=$((ko + 1)); fi
    sleep 0.2
  done
  echo "Pendant 30 s : $ok requetes reussies, $ko en echec"
  k rollout status deployment/learning-service --timeout=360s
  echo "Kubernetes a recree une instance :"
  pods
  [ "$ko" -eq 0 ] || erreur "$ko requetes perdues"
}

base() {
  titre "Supprimer le pod PostgreSQL : les donnees restent"
  local u avant apres i
  u="$(url)"
  total() { curl -fs --max-time 10 "$u/api/quizzes" | sed -n 's/.*"totalElements":\([0-9]*\).*/\1/p'; }
  avant="$(total)"
  echo "Quiz avant : $avant"
  k delete pod -l app=learning-db
  k rollout status deployment/learning-db --timeout=240s
  apres=""
  for i in $(seq 1 40); do
    apres="$(total || true)"
    [ -n "$apres" ] && break
    sleep 3
  done
  echo "Quiz apres : ${apres:-aucune reponse}"
  [ -n "$avant" ] && [ "$avant" = "$apres" ] || erreur "donnees differentes"
}

nettoyer() { kubectl delete namespace "$NS" --ignore-not-found; }

case "${1:-}" in
  image|deployer|charge|panne|base|nettoyer) "$1" ;;
  tout) image; deployer; charge; panne; base; titre "Scenario termine" ;;
  *) echo "Usage : bash $0 {tout|image|deployer|charge|panne|base|nettoyer}"; exit 1 ;;
esac
