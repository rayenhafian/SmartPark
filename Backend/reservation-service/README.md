# SmartPark — MS4 Reservation Service

Spring Boot 3.3 / Java 17 / Spring Data JPA / MySQL / RabbitMQ / OpenFeign. Section 5.4 de la documentation SmartPark.

## Lancer dans VS Code
1. XAMPP : démarrer **MySQL** (port 3306, `root` sans mot de passe). `reservation_db` est créée au démarrage.
   Autre compte : variables `DB_USER` / `DB_PASSWORD`.
2. Keycloak (8080) et RabbitMQ (5672). Avec Docker, depuis la racine : `docker compose up -d keycloak rabbitmq`.
   Sans Docker : Keycloak en zip (voir `Backend/keycloak/README.md`) et RabbitMQ installé sur le PC.
3. `eureka-server` (8761), `user-service` (8081), `payment-service` (8084), `api-gateway` (8085).
4. Ce service, port **8083** : `ReservationServiceApplication` → Run, ou `mvnw.cmd spring-boot:run`.

**Tant que MS3 n'est pas dans develop**, lancer MS4 avec un MS3 simulé en mémoire :
`mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=mock-ms3"`.

Tests : `mvnw.cmd test` (H2, services distants simulés). Requêtes : `requests.http` ou la collection `postman/`.

## API (doc 5.4.3)
| Méthode | URI | Accès | Codes |
|---|---|---|---|
| POST | `/api/reservations` | conducteur | 201, 400, 401, 403, 404, 409, 503 |
| GET | `/api/reservations/me?status=&page=&size=` | conducteur | 200, 401 |
| GET | `/api/reservations/{id}` | propriétaire, ADMIN | 200, 401, 403, 404 |
| POST | `/api/reservations/{id}/cancel` | propriétaire, ADMIN | 200, 401, 403, 404, 409, 503 |
| GET | `/api/reservations/{id}/qrcode` | propriétaire, ADMIN | 200, 401, 403, 404, 409 |
| GET | `/api/reservations?status=` | ADMIN | 200, 401, 403 |


## Chapitre 4 — Eureka et Actuator
- S'enregistre sous le nom **RESERVATION-SERVICE** ; la Gateway route vers `lb://reservation-service`.
- `/actuator/health` contient **reservationData** : réservations en attente, confirmées, actions à reprendre.
- Arrêter MySQL → MS4 passe **DOWN** dans le dashboard après environ 30 s.

## Chapitre 5 — API Gateway et Swagger
- Swagger UI de MS4 : http://localhost:8083/swagger-ui.html
- Portail unifié : http://localhost:8085/swagger-ui.html (choisir **reservation-service** en haut à droite)
- Bouton **Authorize** : coller le JWT Keycloak (sans « Bearer »)

## Chapitre 6 — Appels synchrones (OpenFeign)
| Vers | Appel | En cas de panne |
|---|---|---|
| MS1 `user-service` | `GET /api/users/keycloak/{id}/validation` | 503, aucune place bloquée |
| MS3 `parking-info-service` | `POST /api/parkings/{id}/holds` | 503, rien n'est créé |
| MS3 | `POST /api/holds/{id}/confirm`, `DELETE /api/holds/{id}` | repris par la tâche planifiée |
| MS5 `payment-service` | `POST /api/payments` | 503, `PAYMENT_FAILED`, place libérée |
| MS5 | `POST /api/payments/{ref}/refunds` | repris par la tâche planifiée |

Connexion 2 s, réponse 5 s, une seule nouvelle tentative vers MS1 et MS3, aucune vers MS5, disjoncteur Resilience4j.

Suivi : l'en-tête `X-Correlation-Id` est repris (ou généré), affiché dans les logs, renvoyé dans la réponse et transmis
à MS1, MS3 et MS5.

Répartition de charge : lancer une 2e instance avec `PORT=8093` ; la Gateway alterne entre les deux (Round Robin).

## Chapitre 7 — Événements RabbitMQ
- Consomme `reservation.payment-events` (MS5). Trois essais, puis `reservation.payment-events.dlq`.
- Publie sur l'exchange topic `smartpark.reservation.events` : `reservation.created`, `reservation.confirmed`,
  `reservation.cancelled`. Les événements passent par la table `outbox_event` : RabbitMQ arrêté = retard, pas de perte.

## Chapitre 8 — Keycloak
Le JWT du conducteur est transmis à MS1, MS3 et MS5. Sans conducteur connecté (événement, tâche planifiée), MS4
utilise un compte de service Keycloak : `SERVICE_CLIENT_ID` / `SERVICE_CLIENT_SECRET` (par défaut le client `api-gateway` du realm, rôle ADMIN).

## Règles de la doc couvertes
- Blocage de 10 minutes, durée maximale de 24 h, annulation d'une réservation confirmée jusqu'à 1 h avant le début.
- Paiement reçu après expiration ou annulation : jamais confirmé, remboursement demandé.
- Une réservation n'est jamais supprimée ; chaque changement de statut ajoute une ligne dans `reservation_status_history`.
- Heures en `Africa/Tunis`, y compris dans Docker (conteneurs en UTC).

Colonnes ajoutées au modèle de la documentation : `spotNumber`, `paidAt`, `refundPending`, et la table `outbox_event`.

## Chapitre 9 — Docker
`docker compose --profile full up -d --build reservation-service` depuis la racine. Dans Docker, la base est le conteneur
`mysql` (port 3307 du PC), pas XAMPP.

## Structure
- `entity/` Reservation, ReservationStatusHistory, QrCode, OutboxEvent
- `repository/` Spring Data JPA
- `service/` ReservationService (création, annulation, consultation), ReservationLifecycle (changements de statut et
  reprises), PaymentResultHandler (résultat du paiement), QrCodeService
- `controller/` endpoints de la section 5.4.3
- `client/` clients OpenFeign, fallbacks, transmission du JWT ; `MockParkingServiceClient` = MS3 simulé
- `messaging/` topologie RabbitMQ, écoute des paiements, publication des événements
- `scheduler/` expirations et reprises planifiées
- `security/` JWT Keycloak (realm_access → ROLE_xxx), règle « sub = driverKeycloakId », sinon 403
- `exception/` format d'erreur JSON commun (timestamp, status, error, message, path)
- `health/` HealthIndicator personnalisé ; `config/` contrat OpenAPI
