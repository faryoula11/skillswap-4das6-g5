#!/usr/bin/env bash
# ==============================================================================
# Déploie credit-service (MS4) sur Kubernetes.
# Fonctionne avec : Kubernetes de Docker Desktop, Minikube, Kind,
# ou le playground Kubernetes de KillerCoda (https://killercoda.com/playgrounds/scenario/kubernetes).
#
# Depuis la racine du dépôt :
#   bash Backend/credit-service/k8s/deploy-k8s.sh
# ==============================================================================
set -euo pipefail

K8S_DIR="Backend/credit-service/k8s"
IMAGE="skillswap-credit-service:latest"
NS="skillswap"

if [ ! -d "$K8S_DIR" ]; then
  echo "Lancer ce script depuis la racine du dépôt skillswap-4das6-g5" >&2
  exit 1
fi

echo "=== [1/5] Cluster utilisé ==="
kubectl config current-context
kubectl get nodes

echo "=== [2/5] Construction de l'image $IMAGE ==="
CTX="$(kubectl config current-context)"
if [[ "$CTX" == minikube* ]]; then
  # construire directement dans le Docker de Minikube
  eval "$(minikube docker-env)"
  docker build -t "$IMAGE" Backend/credit-service
elif command -v docker >/dev/null 2>&1; then
  docker build -t "$IMAGE" Backend/credit-service
  if [[ "$CTX" == kind-* ]]; then
    kind load docker-image "$IMAGE" --name "${CTX#kind-}"
  elif ! [[ "$CTX" == docker-desktop ]]; then
    # cluster kubeadm (KillerCoda) avec containerd : importer l'image sur chaque nœud joignable
    if command -v ctr >/dev/null 2>&1; then
      docker save "$IMAGE" | sudo ctr -n k8s.io images import -
      for node in $(kubectl get nodes -o name | sed 's#node/##'); do
        if [ "$node" != "$(hostname)" ] && ssh -o BatchMode=yes -o ConnectTimeout=3 "$node" true 2>/dev/null; then
          docker save "$IMAGE" | ssh "$node" sudo ctr -n k8s.io images import -
        fi
      done
    fi
  fi
else
  echo "Docker est nécessaire pour construire l'image" >&2
  exit 1
fi

echo "=== [3/5] Application des manifestes ==="
kubectl apply -f "$K8S_DIR/00-namespace.yaml"
kubectl apply -f "$K8S_DIR/01-config.yaml"
kubectl apply -f "$K8S_DIR/02-mysql.yaml"
kubectl apply -f "$K8S_DIR/03-credit-service.yaml"

echo "=== [4/5] Attente du démarrage (MySQL puis 2 pods credit-service) ==="
kubectl -n "$NS" rollout status deployment/credit-mysql --timeout=300s
kubectl -n "$NS" rollout status deployment/credit-service --timeout=420s

echo "=== [5/5] État du déploiement ==="
kubectl -n "$NS" get pods,svc,hpa,pdb -l 'app in (credit-service,credit-mysql)' -o wide

echo ""
echo "=========================================================================="
echo "  credit-service déployé sur Kubernetes (2 réplicas)."
echo "  Accès :"
echo "    - Docker Desktop / KillerCoda : http://localhost:30084/swagger-ui.html (NodePort)"
echo "    - Minikube : minikube service credit-service -n $NS --url"
echo "    - Partout  : kubectl -n $NS port-forward svc/credit-service 8084:8084"
echo "  Démonstration (répartition de charge, panne, montée en charge) :"
echo "    bash $K8S_DIR/demo-k8s.sh"
echo "  Suppression : kubectl delete -f $K8S_DIR/03-credit-service.yaml -f $K8S_DIR/02-mysql.yaml -f $K8S_DIR/01-config.yaml"
echo "=========================================================================="
