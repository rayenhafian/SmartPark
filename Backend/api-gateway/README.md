# SmartPark — API Gateway (chapitre 5)

Point d'entrée unique de SmartPark : le frontend et Postman n'appellent **que** la Gateway.

- Port : **8085** — Swagger unifié : http://localhost:8085/swagger-ui.html
- Ordre de démarrage : MySQL → **Eureka (8761)** → microservices → **Gateway**
- Lancer : `GatewayApplication` → Run (ou `mvn spring-boot:run`)
- Routes actives : http://localhost:8085/actuator/gateway/routes

## Routes (configuration dynamique `lb://`, via Eureka)
| Chemin entrant | Microservice | Remarque |
|---|---|---|
| `/api/users/**`, `/api/vehicles/**` | `lb://user-service` (MS1, 8081) | |
| `/api/parkings/**`, `/api/spots/**`, `/api/sensors/**` | `lb://parking-info-service` (MS3, 8082) | |
| `/api/reservations/**` | `lb://reservation-service` (MS4, 8083) | |
| `GET /api/payments/**`, `POST /api/payments/webhook` | `lb://payment-service` (MS5, 8084) | initiation et remboursements : MS4 seulement |
| `/api/holds/**`, `/api/parkings/*/holds/**` | — | **404** : blocages internes, appelés par MS4 via OpenFeign |
| `/<service>/v3/api-docs` | `lb://<service>/v3/api-docs` | alimente le Swagger unifié |

## Chapitre 8 — sécurité Keycloak
La Gateway est un **OAuth2 Resource Server** : toute requête `/api/**` sans JWT valide du realm `smartpark`
reçoit **401 directement à la Gateway**, sans atteindre le microservice. Le header `Authorization: Bearer <JWT>`
est ensuite transmis tel quel : chaque microservice revérifie le token et applique ses règles de rôles.

Accès sans token : `OPTIONS` (CORS), `/actuator/health`, `/actuator/info`, Swagger (`/swagger-ui.html`,
`/<service>/v3/api-docs`) et `POST /api/payments/webhook` (signature HMAC vérifiée par MS5).
Issuer : `KEYCLOAK_ISSUER_URI` (défaut `http://localhost:8080/realms/smartpark`). Keycloak : voir `Backend/keycloak`.
CORS : seul `http://localhost:4200` (Angular) est autorisé.

## Partie 2 — configuration statique
Profil `static` (`SPRING_PROFILES_ACTIVE=static`) :
- Méthode 1 (Java) : `config/StaticRoutesConfig.java` → `/static/api/users/**` vers `http://localhost:8081`
- Méthode 2 (fichier) : `application-static.yml` → `uri: http://localhost:808x`, sans Eureka

| | Dynamique `lb://user-service` | Statique `http://localhost:8081` |
|---|---|---|
| Eureka | nécessaire | inutile |
| Port/IP qui change | trouvé automatiquement | la route casse |
| Plusieurs instances | load balancing automatique | une seule adresse |

## Partie 3 — load balancing
1. Lancer **deux instances** de MS1 : 8081 et 8091 (`PORT=8091` ou `--server.port=8091`).
2. Envoyer plusieurs fois `GET http://localhost:8085/user-service/v3/api-docs` (ou une requête `/api/users/...`).
3. Dans la console de la Gateway, chercher les lignes `[LB] ... -> instance localhost:8081 / 8091`.

- **Question 2.b** : les instances alternent 8081 → 8091 → 8081 → 8091 : c'est **Round Robin**
  (`RoundRobinLoadBalancer`, stratégie par défaut de Spring Cloud LoadBalancer).
- **Question 3** : autres stratégies : Round Robin, Random, Weighted, Zone preference, Same instance preference,
  Health-check based (Weighted Response Time / Zone Avoidance venaient de Netflix Ribbon).
  Random est configuré pour **user-service uniquement** (`config/LoadBalancerConfig.java`).
  Activer avec `USER_SERVICE_RANDOM=true`, relancer la Gateway : l'ordre des instances devient irrégulier.

## Partie 4 — documentation et tests
- Chaque microservice ajoute `springdoc-openapi-starter-webmvc-ui` et autorise `/v3/api-docs/**`, `/swagger-ui/**`.
- Portail unifié : http://localhost:8085/swagger-ui.html (menu en haut à droite : choix du service).
- Postman : collection `SmartPark_API_Gateway.postman_collection.json` (variables `gateway`, `token`).
