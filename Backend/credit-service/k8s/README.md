# credit-service — Kubernetes (orchestration, répartition de charge, tolérance aux pannes)

**Kubernetes** (k8s) est un orchestrateur : on lui décrit l'état voulu (« 2 copies de credit-service, toujours en marche »)
dans des fichiers YAML, et il s'occupe de lancer les conteneurs, de répartir les requêtes et de remplacer ceux qui tombent.

## Les fichiers

| Fichier | Ressources | À quoi ça sert |
|---|---|---|
| `00-namespace.yaml` | Namespace `skillswap` | espace commun des microservices SkillSwap |
| `01-config.yaml` | ConfigMap + Secret | variables d'environnement ; mots de passe à part, hors de l'image |
| `02-mysql.yaml` | PVC + Deployment + Service | base dédiée `credit_db`, données conservées si le pod redémarre |
| `03-credit-service.yaml` | Deployment, Service, HPA, PDB | le microservice (voir ci-dessous) |
| `deploy-k8s.sh` | — | construit l'image et applique tout |
| `demo-k8s.sh` | — | démonstration en 3 étapes pour la soutenance |

## Ce que démontre `03-credit-service.yaml`

| Mot-clé | Définition simple | Dans credit-service |
|---|---|---|
| **Deployment, `replicas: 2`** | nombre de copies (pods) qui doivent toujours tourner | 2 pods credit-service identiques |
| **Service (NodePort 30084)** | une adresse unique devant les pods ; **répartit la charge** entre eux | `credit-service:8084` dans le cluster, `:30084` depuis l'extérieur |
| **readinessProbe** | « es-tu prêt ? » ; sinon le pod ne reçoit plus de requêtes | `GET /actuator/health` toutes les 10 s |
| **livenessProbe** | « es-tu vivant ? » ; sinon Kubernetes **redémarre** le conteneur | `GET /actuator/health` toutes les 15 s |
| **startupProbe** | laisse le temps à Spring Boot de démarrer | jusqu'à 3 minutes |
| **RollingUpdate `maxUnavailable: 0`** | mise à jour pod par pod, **sans coupure** | toujours 2 pods disponibles |
| **HPA** | **autoscaling** : ajoute des pods quand le CPU monte | de 2 à 5 pods au-delà de 70 % de CPU |
| **PodDisruptionBudget** | protège pendant une maintenance du nœud | au moins 1 pod toujours en service |
| **initContainer** | petit conteneur lancé avant le service | attend que MySQL réponde |

`/actuator/info` renvoie le **nom du pod** qui a répondu : c'est ce qui permet de voir la répartition de charge.

> Eureka n'est pas déployé dans ce cluster : dans Kubernetes, c'est le Service qui joue le rôle de découverte
> et de répartition de charge. Avec `docker compose`, c'est Eureka + la Gateway (`lb://CREDIT-SERVICE`).

## Lancer

Prérequis, au choix :
- **Docker Desktop** : Settings → Kubernetes → *Enable Kubernetes* ;
- **Minikube** ou **Kind** ;
- **KillerCoda** : https://killercoda.com/playgrounds/scenario/kubernetes (cluster prêt, rien à installer).

Depuis la racine du dépôt :

```bash
bash Backend/credit-service/k8s/deploy-k8s.sh
kubectl -n skillswap get pods,svc,hpa,pdb
```

Accès : `http://localhost:30084/swagger-ui.html` (Docker Desktop),
ou `kubectl -n skillswap port-forward svc/credit-service 8084:8084` puis `http://localhost:8084/swagger-ui.html`.

## Démonstration (soutenance)

```bash
bash Backend/credit-service/k8s/demo-k8s.sh
```

1. **Répartition de charge** : 10 requêtes, réparties entre les 2 pods (le nom du pod change).
2. **Tolérance aux pannes** : un pod est supprimé en direct ; le service répond toujours avec l'autre,
   et Kubernetes recrée le pod manquant tout seul.
3. **Mise à l'échelle** : passage à 3 pods, puis retour à 2.

L'autoscaling (HPA) a besoin de `metrics-server` (`kubectl top pods` doit fonctionner) ;
sur Minikube : `minikube addons enable metrics-server`.

## Vérification automatique

Le workflow GitHub Actions `credit-service-ci.yml` crée un cluster **Kind** à chaque push,
y déploie ces manifestes et vérifie que les 2 pods sont prêts et que la charge est bien répartie.

## Supprimer

```bash
kubectl delete -f Backend/credit-service/k8s/03-credit-service.yaml \
               -f Backend/credit-service/k8s/02-mysql.yaml \
               -f Backend/credit-service/k8s/01-config.yaml
```
