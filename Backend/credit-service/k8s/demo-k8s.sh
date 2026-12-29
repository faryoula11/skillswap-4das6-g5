#!/usr/bin/env bash
# ==============================================================================
# Démonstration Kubernetes de credit-service pour la soutenance :
#   1. répartition de charge : les requêtes sont servies par des pods différents
#   2. tolérance aux pannes : un pod supprimé est recréé, le service continue de répondre
#   3. mise à l'échelle : passage à 3 pods, puis retour à 2
# Usage : bash Backend/credit-service/k8s/demo-k8s.sh
# ==============================================================================
set -euo pipefail
NS="skillswap"
URL="http://credit-service:8084/actuator/info"

# Lance 10 requêtes depuis l'intérieur du cluster (comme le ferait la Gateway)
# et affiche quel pod a répondu à chacune.
call_service() {
  kubectl -n "$NS" run "curl-demo-$RANDOM" --rm -i --restart=Never --quiet \
    --image=curlimages/curl:8.10.1 -- sh -c \
    "for i in \$(seq 1 10); do p=\$(curl -s $URL | grep -o '\"name\":\"[^\"]*\"' | cut -d'\"' -f4); echo \"requête \$i -> pod \$p\"; sleep 0.3; done"
}

pause() { echo ""; read -r -p "▶ Entrée pour continuer..." _ || true; echo ""; }

echo "=== Pods credit-service actuels ==="
kubectl -n "$NS" get pods -l app=credit-service -o wide
pause

echo "=== 1. Répartition de charge (Service Kubernetes) ==="
echo "Le Service « credit-service » envoie chaque nouvelle connexion à l'un des pods prêts :"
call_service
pause

echo "=== 2. Tolérance aux pannes : suppression d'un pod en direct ==="
VICTIM=$(kubectl -n "$NS" get pods -l app=credit-service -o jsonpath='{.items[0].metadata.name}')
echo "Suppression du pod $VICTIM ..."
kubectl -n "$NS" delete pod "$VICTIM" --wait=false
sleep 2
kubectl -n "$NS" get pods -l app=credit-service
echo ""
echo "Pendant ce temps, le service répond toujours (pod restant) :"
call_service
echo ""
echo "Kubernetes recrée automatiquement le pod manquant (2 réplicas demandés) :"
kubectl -n "$NS" rollout status deployment/credit-service --timeout=300s
kubectl -n "$NS" get pods -l app=credit-service
pause

echo "=== 3. Mise à l'échelle : 3 pods ==="
kubectl -n "$NS" scale deployment/credit-service --replicas=3
kubectl -n "$NS" rollout status deployment/credit-service --timeout=300s
kubectl -n "$NS" get pods -l app=credit-service
call_service
echo ""
echo "Retour à 2 pods (le HPA peut ensuite monter jusqu'à 5 selon le CPU) :"
kubectl -n "$NS" scale deployment/credit-service --replicas=2
kubectl -n "$NS" get hpa credit-service-hpa || true
echo ""
echo "Fin de la démonstration."
