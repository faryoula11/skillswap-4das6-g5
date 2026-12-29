# learning-config-repo

Configuration centralisee du module learning, lue par `learning-config-server` (port 8888, profil `native`).

| Fichier | Lu par |
| --- | --- |
| `application.properties` | tous les services (Eureka, Actuator) |
| `learning-service.properties` | learning-service (regles metier, info) |
| `learning-api-gateway.properties` | learning-api-gateway (routes, Keycloak) |

Le nom du fichier doit etre egal au `spring.application.name` du service.

Verifier ce que recoit un service :

```
curl http://localhost:8888/learning-service/default
curl http://localhost:8888/learning-api-gateway/default
```

Apres une modification, **redemarrer le service** pour qu'il prenne la nouvelle valeur.
