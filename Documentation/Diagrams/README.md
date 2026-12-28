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
| MS2 skill-service | [synchrone](skill-service_sync.png) · [asynchrone](skill-service_async.png) · [interactions](skill-service_interactions.png) · [classes](skill-service_diagramme_classes.png) |
| MS3 exchange-service | [Cycle d'un échange](exchange-service_sequence_cycle-echange.png) |
| MS4 credit-service | [Escrow des crédits](credit-service_sequence_escrow.png) |
| MS5 review-service | [Donner un avis](review-service_sequence_avis.png) |
| MS6 forum-service | [Poser une question](forum-service_sequence_poser-question.png) · [Réponse d'expert](forum-service_sequence_reponse-expert.png) · [Modération](forum-service_sequence_moderation.png) · [Refresh de config](forum-service_sequence_config-refresh.png) |
| MS7 recommendation-service | [Graphe et recommandations](recommendation-service_sequence_recommandations.png) |

Les fichiers `.mmd` (Mermaid) et le fichier `.md` sont les sources : `mmdc -i fichier.mmd -o fichier.png -s 2 -b white`.
