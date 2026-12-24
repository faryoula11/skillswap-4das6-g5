# MS7 · Recommendation Service (SkillSwap — FastAPI + Neo4j)

Microservice commun de recommandations migré en **Python / FastAPI + Neo4j (Cypher) + RabbitMQ (`aio-pika`) + Keycloak JWT + Eureka**.

- **Port** : `8087`
- **Eureka** : `RECOMMENDATION-SERVICE` *(enregistrement & heartbeat automatiques via `app/eureka.py`)*
- **Routes API Gateway (`:8090`)** : `/api/recommendations/**` et `/recommendation/v3/api-docs`
- **Swagger direct** : `http://localhost:8087/swagger-ui.html`
- **Exchange RabbitMQ partagé** : `skillswap.events` *(TopicExchange, durable, JSON)*

---

## 1. Endpoints REST (Tableau 30 — Dossier Technique)

| Méthode | Endpoint | Sécurité | Description |
|---|---|---|---|
| `GET` | `/api/recommendations/skills?userId=&limit=5` | JWT (`USER`/`ADMIN`) | Filtrage collaboratif Cypher : compétences recommandées à apprendre |
| `GET` | `/api/recommendations/teachers?skillId=1&limit=5` | JWT (`USER`/`ADMIN`) | Meilleurs enseignants classés par note moyenne (`RATED`), échanges (`TAUGHT`) et niveau |
| `GET` | `/api/recommendations/stats` | JWT (`ADMIN`) | Statistiques globales du graphe Neo4j (`Member`, `Skill`, relations) |
| `GET` | `/actuator/health` & `/actuator/info` | Public | Santé & informations du service pour Eureka |

---

## 2. Consommateurs RabbitMQ actifs (`app/rabbitmq.py`)

| Membre | Service source | Routing key | Queue | Effet Neo4j |
|---|---|---|---|---|
| **Amal** | `skill-service` | `userskill.*` | `recommendation.userskill.queue` | `OFFERS` / `WANTS` |
| **Feryel** | `exchange-service` | `exchange.completed` | `recommendation.exchange.queue` | `LEARNED` / `TAUGHT` |
| **Malek** | `review-service` | `review.created` | `recommendation.review.queue` | `RATED {score}` |
| **Wiem** | `forum-service` | `forum.topic.created` | `recommendation.forum.queue` | `ASKED_ABOUT {topicId}` (pris en compte dans le filtrage collaboratif) |
| **Emna** | `learning-service` | `certificate.issued`, `certificate.revoked` | `recommendation.certificate.queue` | `CERTIFIED_IN {certificateCode, score, badge}` (supprimée si le certificat est révoqué) |

---

## 3. Lancement local

```bash
# 1. Créer et activer l'environnement virtuel
python -m venv .venv
.venv\Scripts\activate      # Windows
# source .venv/bin/activate # Linux/macOS

# 2. Installer les dépendances
pip install -r requirements.txt

# 3. Variables d'environnement (valeurs par défaut si non définies)
set NEO4J_URI=bolt://localhost:7687
set NEO4J_USERNAME=neo4j
set NEO4J_PASSWORD=skillswap123
set RABBITMQ_URL=amqp://guest:guest@localhost:5672/
set EUREKA_URI=http://localhost:8761/eureka
set KEYCLOAK_ISSUER_URI=http://localhost:8180/realms/skillswap

# 4. Démarrer FastAPI sur le port 8087
uvicorn app.main:app --host 0.0.0.0 --port 8087 --reload
```

### Lancer les tests unitaires
```bash
pytest -v
```

### Démarrer Neo4j avec Docker
```bash
docker run -d --name skillswap-neo4j -p 7474:7474 -p 7687:7687 \
  -e NEO4J_AUTH=neo4j/skillswap123 neo4j:5
```
