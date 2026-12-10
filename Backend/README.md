# SkillSwap - Backend

| Module | Role | Port | Nom dans Eureka |
|---|---|---|---|
| `config-repo` | Dossier (pas un service) : fichiers de configuration centralisee | - | - |
| `config-server` | Sert le contenu de `config-repo` aux microservices | 8888 | - |
| `eureka-server` | Annuaire des microservices | 8761 | - |
| `learning-service` | MS1 : suivi des acquis et evaluation (quiz, scores, badges, progression) | 8081 | `LEARNING-SERVICE` |

`pom.xml` (racine) regroupe les modules (`config-server`, `eureka-server`, `learning-service`) ; `config-repo` est un simple dossier. Les autres microservices du groupe (credit, skill, exchange, notification...) s'ajouteront de la meme facon : un dossier + une ligne `<module>`.

## Lancer (ordre important)

1. **IntelliJ** : File -> Open -> choisir `Backend/pom.xml` -> *Open as Project*, puis *Load Maven Changes*.
2. Lancer **`ConfigServerApplication`** (port 8888). Verifier : http://localhost:8888/learning-service/default -> JSON avec les proprietes de `config-repo`.
3. Lancer **`EurekaServerApplication`** (port 8761). Ouvrir http://localhost:8761 : *No instances available*.
4. Lancer **`LearningServiceApplication`**. Rafraichir le dashboard : **LEARNING-SERVICE** apparait (statut UP, port 8081).

Le dossier de travail de `ConfigServerApplication` doit etre `Backend/config-server` (valeur par defaut d'IntelliJ pour un module Maven) : le chemin `file:../config-repo` en depend.

## Lancer une 2e instance (test de montee en charge)

IntelliJ -> Run -> Edit Configurations -> selectionner `LearningServiceApplication` -> **Copy Configuration** -> nommer `LearningService-8091` -> *Modify options* -> *Add VM options* -> `-Dserver.port=8091` -> Apply -> Run.

Dans le dashboard, LEARNING-SERVICE affiche maintenant **2 instances** (8081 et 8091). Chaque instance a sa propre base H2 en memoire : un quiz cree sur 8081 n'existe pas sur 8091 (c'est normal).

En ligne de commande : `mvn spring-boot:run -Dspring-boot.run.arguments=--server.port=8091` (dans `learning-service`).

## Verifications (captures pour le README du groupe)

- Dashboard Eureka avec LEARNING-SERVICE en 2 instances : http://localhost:8761
- Sante : http://localhost:8081/actuator/health -> `{"status":"UP", ...}`
- Config : http://localhost:8888/learning-service/default (modifier `info.app.version` dans `config-repo/learning-service.properties`, redemarrer learning-service, relire `/actuator/info`)
- Infos : http://localhost:8081/actuator/info (cliquer sur l'instance dans le dashboard ouvre cette page)
- Metriques : http://localhost:8081/actuator/metrics
- API : http://localhost:8081/swagger-ui.html (et idem sur 8091)

Test de panne : arreter une instance (carre rouge) ; elle disparait du dashboard apres ~90 secondes (3 heartbeats manques).

## Ce qui a ete ajoute pour Eureka (et rien d'autre)

| Fichier | Ajout |
|---|---|
| `eureka-server/` | nouveau module : `@EnableEurekaServer`, port 8761, `register-with-eureka=false`, `fetch-registry=false` |
| `config-server/` | nouveau module : `@EnableConfigServer`, port 8888, profil `native`, lit `../config-repo` |
| `config-repo/` | `application.properties` (commun : Eureka, Actuator) et `learning-service.properties` (regles metier, `info.app.*`) |
| `learning-service/pom.xml` | `spring-cloud-starter-config` + dependances `spring-cloud-starter-netflix-eureka-client` et `spring-boot-starter-actuator` + BOM Spring Cloud 2023.0.4 (compatible Spring Boot 3.3.x) |
| `LearningServiceApplication.java` | annotation `@EnableDiscoveryClient` |
| `application.properties` | `spring.config.import=optional:configserver:http://localhost:8888` ; les proprietes Eureka / Actuator / `info.app.*` / `learning.*` ont ete deplacees dans `config-repo` |
| `LearningApiTests.java` | `@SpringBootTest(properties = "eureka.client.enabled=false")` : les tests n'ont pas besoin du serveur Eureka (et `optional:` laisse demarrer sans config-server) |

Pas d'appel entre services pour l'instant : `learning.exchange.verify=false` et `learning.skill.verify=false` restent actifs (implementations "Noop"). L'integration (OpenFeign, RabbitMQ, Gateway) viendra plus tard.
