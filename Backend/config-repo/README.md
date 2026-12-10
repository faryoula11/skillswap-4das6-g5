# config-repo

Dossier de configuration centralisee, lu par `config-server` (port 8888).

- `application.properties` : valeurs communes a tous les services (Eureka, Actuator).
- `<nom-du-service>.properties` : valeurs propres a un service (ex. `learning-service.properties`).

Pour ajouter un service : creer `<spring.application.name>.properties` ici. Modifier un fichier puis **redemarrer le service** pour prendre la valeur (pas de rafraichissement automatique dans cette version).
