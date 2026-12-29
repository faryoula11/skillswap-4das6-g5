# Diagrammes SkillSwap — Validation 2

## Architecture

| Diagramme | Fichier |
|---|---|
| Architecture globale V2 (Gateway, Eureka, Config Server, Keycloak, 7 microservices, bases, RabbitMQ, monitoring) | [SkillSwap_architecture_globale_V2.png](SkillSwap_architecture_globale_V2.png) · [.mmd](SkillSwap_architecture_globale_V2.mmd) |
| Architecture + séquences transverses (sources Mermaid) | [SkillSwap_Architecture_et_Sequences_V2.md](SkillSwap_Architecture_et_Sequences_V2.md) |
| Authentification Keycloak 401 / 403 / 200 | [SkillSwap_sequence_auth-401-403.png](SkillSwap_sequence_auth-401-403.png) |
| Scénario métier complet (compétence → échange → crédits → avis → MS7) | [SkillSwap_sequence_scenario-complet.png](SkillSwap_sequence_scenario-complet.png) |
| Refresh du Config Server (skill-service) | [SkillSwap_sequence_config-refresh.png](SkillSwap_sequence_config-refresh.png) |

## Séquences par microservice

| Microservice | Diagramme(s) |
|---|---|
| MS1 learning-service | [Évaluation et certificat](learning-service_sequence_certificat.png) |
| MS2 skill-service | [Déclarer une compétence et appels OpenFeign entrants](skill-service_sync.png) · [Événements publiés et consommés](skill-service_async.png) |
| MS3 exchange-service | [Cycle d'un échange](exchange-service_sequence_cycle-echange.png) |
| MS4 credit-service | [Inscription et bonus](credit-service_sequence_inscription.png) · [Blocage des crédits](credit-service_sequence_blocage-credits.png) · [Transfert ou remboursement](credit-service_sequence_fin-echange.png) · [401 / 403](credit-service_sequence_securite-401-403.png) · [Config Server](credit-service_sequence_config-server.png) — sources : [credit-service_sequences.md](credit-service_sequences.md) |
| MS5 review-service | [Donner un avis](review-service_sequence_avis.png) |
| MS6 forum-service | [Poser une question](forum-service_sequence_poser-question.png) · [Réponse d'expert](forum-service_sequence_reponse-expert.png) · [Modération](forum-service_sequence_moderation.png) · [Refresh de config](forum-service_sequence_config-refresh.png) |
| MS7 recommendation-service | [Graphe et recommandations](recommendation-service_sequence_recommandations.png) |

Les fichiers `.mmd` (Mermaid) et le fichier `.md` sont les sources : `mmdc -i fichier.mmd -o fichier.png -s 2 -b white`.
