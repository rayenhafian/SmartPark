# SmartPark — MS1 User Service

Spring Boot 3.3 / Java 17 / Spring Data JPA / MySQL. Implémente la section 5.1 de la documentation SmartPark.

## Lancer dans VS Code
1. Installer le « Extension Pack for Java » et « Spring Boot Extension Pack » (proposés automatiquement à l'ouverture).
2. MySQL : démarrer MySQL dans XAMPP (port 3306). Par défaut le service se connecte avec `root` sans mot de passe et crée `user_db` tout seul. Autre mot de passe : variables `DB_USER` / `DB_PASSWORD`. (Docker : `docker compose up -d`.)
3. Keycloak : un realm `smartpark` avec un rôle `ADMIN` (variable `KEYCLOAK_ISSUER_URI` si l'URL diffère).
4. F5 (configuration « UserServiceApplication ») ou `./mvnw spring-boot:run` / `mvn spring-boot:run`.

Le service écoute sur http://localhost:8081. Voir `requests.http` pour tester l'API.

## Chapitre 5 — API Gateway et Swagger
- Swagger UI de MS1 : http://localhost:8081/swagger-ui.html — contrat : http://localhost:8081/v3/api-docs
- Via la Gateway (port 8085) : `/api/users/**` et `/api/vehicles/**` → `lb://user-service`
- Portail unifié : http://localhost:8085/swagger-ui.html (choisir **user-service** en haut à droite)
- Bouton **Authorize** : coller le JWT Keycloak (sans « Bearer »)
- Deux instances pour le load balancing : configurations VS Code « MS1 - port 8081 » et « MS1 - port 8091 »
- `/v3/api-docs/**` et `/swagger-ui/**` sont publics ; toutes les routes `/api/**` exigent toujours un JWT

## Chapitre 4 — Eureka et Actuator
Ordre de démarrage : MySQL → Eureka Server (8761) → MS1.

- MS1 s'enregistre dans Eureka sous le nom **USER-SERVICE** (`spring.application.name=user-service`).
  C'est ce nom qu'utilisent la Gateway (`lb://user-service`) et MS4 (`@FeignClient("user-service")`).
- Sans Eureka : `EUREKA_ENABLED=false`. Config Server reste désactivé (`CONFIG_ENABLED=true` pour l'activer).
- Deuxième instance : `PORT=8091` (ou `-Dserver.port=8091`) → deux instances `user-service:8081` et `user-service:8091`.
- `eureka.client.healthcheck.enabled=true` : Eureka reçoit le vrai statut de `/actuator/health`.
  Arrêter MySQL → MS1 passe **DOWN** dans le dashboard → MS4 ne l'appelle plus.

| Endpoint | Accès | Contenu |
|---|---|---|
| `/actuator/health` | public | db, diskSpace, ping, discoveryComposite, **userData** (indicateur personnalisé) |
| `/actuator/info` | public | nom, version, description, équipe, Java |
| `/actuator/metrics` | public (GET) | `jvm.memory.used`, `http.server.requests`… |
| `/actuator/loggers` | GET public, POST rôle ADMIN | changer le niveau de log sans redémarrer |

Indicateurs personnalisés (package `health/`) :
- `userData` : lit `user_db` (nombre de profils, profils actifs) ; DOWN si la lecture échoue.
- `keycloak` : vérifie que Keycloak répond ; activé avec `KEYCLOAK_HEALTH_ENABLED=true`.

## Structure
- `entity/` UserProfile, Vehicle (1—N)
- `repository/` Spring Data JPA
- `service/` règles métier (409 sur e-mail/immatriculation, validation conducteur)
- `controller/` endpoints de la section 5.1.3
- `security/` JWT Keycloak (rôles realm_access → ROLE_ADMIN) + règle « sub = keycloakId », sinon 403
- `exception/` format d'erreur JSON de la doc
- `health/` HealthIndicator personnalisés (chapitre 4)
- `config/OpenApiConfig.java` contrat OpenAPI + schéma JWT (chapitre 5)
