# forum-service — déploiement cloud (KillerCoda) et refresh du Config Server

## 1. Déploiement sur KillerCoda

**KillerCoda** est un site qui prête gratuitement une machine Linux (Ubuntu) dans le navigateur, pour environ 1 heure,
avec Docker déjà installé. On y lance forum-service comme on le ferait sur un vrai serveur cloud (AWS, Azure…).

Ce qui est lancé (`docker-compose.cloud.yml`) :

| Conteneur | Rôle | Port |
|---|---|---|
| mysql | base privée du forum (`forum_db`) | interne |
| config-server | configuration centralisée (fichier `forum-service.yml`) | 8888 |
| forum-service | le microservice, construit depuis son `Dockerfile` | 8086 |
| prometheus | collecte les métriques toutes les 5 s | 9090 |
| grafana | tableau « Forum SkillSwap » | 3000 |

**Mode autonome** : Eureka, RabbitMQ et Keycloak ne sont pas lancés pour rester léger.
La lecture du forum, Swagger, les métriques et le refresh marchent ; poser une question sans compte renvoie **401** (la sécurité reste active).

Étapes :

1. Ouvrir https://killercoda.com/playgrounds/scenario/ubuntu
2. Lancer :
   ```bash
   git clone -b integration-feriel-molka-amal-emna https://github.com/faryoula11/skillswap-4das6-g5.git
   cd skillswap-4das6-g5
   bash Backend/forum-service/deploy/cloud/deploy-killercoda.sh
   ```
3. Le script construit les images, attend que forum-service soit UP, puis fait 6 tests de fumée
   (health, lecture des sujets, règles, 401 sans token, Swagger, métriques).
4. Menu **Traffic / Ports** de KillerCoda : port 8086 (`/swagger-ui.html`), 3000 (Grafana, admin/admin), 9090 (Prometheus `/targets`).

Même procédure sur une VM AWS EC2 avec Docker (ouvrir les ports 8086, 3000, 9090 dans le groupe de sécurité).

## 2. Refresh du Config Server

**Le problème** : sans refresh, changer une valeur de configuration oblige à redémarrer le service (coupure).
**La solution** : `@RefreshScope` + `POST /actuator/refresh`.

- La règle `forum.rules.min-answer-length` (nombre minimal de caractères d'une réponse, 10 par défaut)
  est écrite dans `Backend/config-server/src/main/resources/config/forum-service.yml`.
- `ForumRules` (annoté `@RefreshScope`) lit cette valeur. `ForumService.addAnswer` refuse une réponse trop courte (400).
- `GET /api/forum/rules` renvoie la valeur actuelle ; le front l'affiche sous la zone de réponse.
- Après modification du fichier, `POST http://localhost:8086/actuator/refresh` recrée `ForumRules` avec la nouvelle valeur, **sans redémarrer**.

Démo (sur PC avec `docker compose up`, ou sur KillerCoda) :

```bash
bash Backend/forum-service/deploy/cloud/demo-refresh.sh 30   # passe à 30 caractères
bash Backend/forum-service/deploy/cloud/demo-refresh.sh 10   # revient à 10
```

Le test `ForumRulesRefreshTest` vérifie automatiquement ce comportement : la valeur ne change pas avant le refresh, puis change après.
