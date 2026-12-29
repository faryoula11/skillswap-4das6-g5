# credit-service — déploiement cloud (KillerCoda / AWS EC2)

**KillerCoda** prête gratuitement, dans le navigateur, une machine Linux (Ubuntu) avec Docker déjà installé,
pour environ 1 heure. On y lance credit-service exactement comme sur un vrai serveur cloud.
**AWS EC2** est une machine virtuelle louée chez Amazon : même procédure, en plus il faut installer Docker
(le script le fait).

## Ce qui est lancé (`docker-compose.cloud.yml`)

| Conteneur | Rôle | Port |
|---|---|---|
| `mysql` | base dédiée `credit_db` (volume persistant) | interne |
| `credit-service` | le microservice, construit depuis son `Dockerfile` | 8084 |
| `prometheus` | collecte les métriques toutes les 5 s (`prometheus.cloud.yml`) | 9090 |
| `grafana` | tableau de bord « Credit Service (MS4) » | 3000 |

**Mode autonome** : Eureka, RabbitMQ, Keycloak et le Config Server ne sont pas lancés pour tenir dans une petite VM.
Le service démarre quand même (dépendances optionnelles) et **la sécurité reste active** : sans jeton JWT → `401`.

## KillerCoda (5 minutes)

1. Ouvrir https://killercoda.com/playgrounds/scenario/ubuntu
2. Dans le terminal :
   ```bash
   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
   cd skillswap-4das6-g5
   bash Backend/credit-service/deploy/cloud/deploy-killercoda.sh
   ```
3. Le script construit l'image, attend que credit-service soit `UP`, puis fait 6 tests de fumée :
   santé, `/actuator/info`, `401` sans jeton, Swagger avec `bearerAuth`, tables créées dans MySQL, métriques métier.
4. Menu **Traffic / Ports** (en haut à droite) → saisir :
   - `8084` puis `/swagger-ui.html` : documentation de l'API
   - `3000` : Grafana (admin / admin), tableau « Credit Service »
   - `9090` puis `/targets` : Prometheus, `credit-service` doit être `UP`

## AWS EC2

1. Lancer une instance **Ubuntu 24.04** ou **Amazon Linux 2023**, type `t3.small` (2 Go de RAM).
2. Groupe de sécurité : ouvrir les ports **22, 8084, 3000, 9090**.
3. En SSH sur la VM :
   ```bash
   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
   cd skillswap-4das6-g5
   bash Backend/credit-service/deploy/cloud/deploy-aws-ec2.sh
   ```
   Le script installe Docker si besoin, ajoute de la mémoire swap sur les petites VM, puis lance le déploiement.
4. Ouvrir `http://<IP-publique>:8084/swagger-ui.html`.

## Arrêter

```bash
docker compose -f Backend/credit-service/deploy/cloud/docker-compose.cloud.yml down -v
```
