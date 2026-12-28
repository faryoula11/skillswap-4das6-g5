# Déploiement Kubernetes — `skill-service` (MS2)

Manifestes Kubernetes assurant :
- **Haute disponibilité & Load Balancing** : `Deployment` à **2 replicas** derrière un `Service` (`ClusterIP` + `NodePort :30082`) avec stratégie `RollingUpdate` (`maxUnavailable: 0`).
- **Tolérance aux pannes (Self-Healing)** : `readinessProbe` + `livenessProbe` sur `/actuator/health` ; si un pod tombe, Kubernetes le recrée automatiquement sans interruption de service.
- **Autoscaling horizontal (HPA)** : passage automatique de **2 à 5 pods** dès que le CPU moyen dépasse 70%.
- **Observabilité** : annotations Prometheus (`prometheus.io/scrape: "true"`, `/actuator/prometheus`).

## Déploiement rapide (Docker Desktop Kubernetes / Minikube / Kind)

```bash
# 1. Construire l'image locale
docker build -t skillswap-skill-service:latest Backend/skill-service

# 2. Appliquer tous les manifestes
kubectl apply -f Backend/skill-service/k8s/namespace.yaml
kubectl apply -f Backend/skill-service/k8s/configmap.yaml
kubectl apply -f Backend/skill-service/k8s/secret.yaml
kubectl apply -f Backend/skill-service/k8s/deployment.yaml
kubectl apply -f Backend/skill-service/k8s/service.yaml
kubectl apply -f Backend/skill-service/k8s/hpa.yaml

# 3. Vérifier l'état des 2 pods, du Service et du HPA
kubectl -n skillswap get pods,svc,hpa -o wide
```

## Scénario de démonstration tolérance aux pannes

```bash
# Supprimer un pod en live : le 2e pod continue de répondre et Kubernetes recrée immédiatement le pod manquant
kubectl -n skillswap delete pod -l app=skill-service --wait=false
kubectl -n skillswap get pods -w
```
