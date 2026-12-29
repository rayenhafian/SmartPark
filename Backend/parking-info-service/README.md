# SmartPark — MS3 Parking Information Service

Spring Boot 3.3 / Java 17 / Spring Data JPA / MySQL / RabbitMQ. Section 5.3 de la documentation SmartPark.
La base est **MySQL** (`parking_db`), comme les autres services, et non MongoDB comme dans la première conception.

## Lancer dans VS Code
1. XAMPP : démarrer **MySQL** (3306, `root` sans mot de passe). `parking_db` est créée au démarrage.
2. Keycloak et RabbitMQ, depuis la racine : `docker compose up -d keycloak rabbitmq`.
3. `eureka-server` (8761), puis `api-gateway` (8085).
4. Ce service, port **8082** : `ParkingInfoServiceApplication` → Run, ou `mvnw.cmd spring-boot:run`.

Base vide : trois parkings fictifs sont créés (`parking-1`, `parking-2`, `parking-3`). `DEMO_DATA=false` pour désactiver.
MS4 se lance désormais **sans** le profil `mock-ms3`.

Tests : `mvnw.cmd test` (H2). Requêtes : collection `postman/`.

## API (doc 5.3.3)
| Méthode | URI | Accès | Codes |
|---|---|---|---|
| GET | `/api/parkings?lat=&lng=&radiusKm=&city=&page=&size=` | connecté | 200, 400, 401 |
| GET | `/api/parkings/{id}` | connecté | 200, 401, 404 |
| GET | `/api/parkings/{id}/availability?start=&end=` | connecté | 200, 400, 401, 404 |
| GET | `/api/parkings/{id}/spots?status=` | connecté | 200, 401, 404 |
| POST, PUT | `/api/parkings`, `/api/parkings/{id}` | ADMIN | 201/200, 400, 401, 403, 404, 409 |
| PATCH | `/api/parkings/{id}/status` | ADMIN | 200, 400, 401, 403, 404 |
| POST | `/api/parkings/{id}/spots` | ADMIN | 201, 400, 401, 403, 404, 409 |
| PUT, DELETE | `/api/spots/{id}` | ADMIN | 200/204, 400, 401, 403, 404, 409 |
| POST | `/api/sensors/occupancy` | SENSOR | 200, 400, 401, 403, 404 |
| POST | `/api/parkings/{id}/holds` | MS4 (interne) | 201, 200, 400, 401, 404, 409 |
| POST | `/api/holds/{id}/confirm` | MS4, compte de service | 200, 401, 403, 404, 409 |
| DELETE | `/api/holds/{id}` | MS4 (interne) | 204, 401, 403, 404 |

## Chapitres
- **4, Eureka et Actuator** : nom **PARKING-INFO-SERVICE** ; indicateur **parkingData** ; MySQL arrêté → DOWN.
- **5, Gateway et Swagger** : http://localhost:8082/swagger-ui.html, ou le portail http://localhost:8085/swagger-ui.html.
  Les blocages répondent 404 par la Gateway. 2e instance : `PORT=8092`.
- **6, appels synchrones** : MS4 appelle MS3 par OpenFeign. MS3 n'appelle aucun service métier (doc 5.3.4).
  `X-Correlation-Id` est repris dans les logs et la réponse.
- **7, RabbitMQ** : publie `parking.occupancy-updated` sur `smartpark.parking.events` (table `outbox_event` : RabbitMQ
  arrêté = retard, pas de perte). Consomme `reservation.cancelled` de MS4 : la place est rendue même si l'appel HTTP a
  échoué. Trois essais, puis `parking.reservation-events.dlq`.
- **8, Keycloak** : rôles ADMIN, USER et SENSOR (client `smartpark-sensor`).
- **9, Docker** : `docker compose --profile full up -d --build parking-info-service` depuis la racine.

## Règles métier
- Pas de double réservation : la ligne du parking est verrouillée (`SELECT ... FOR UPDATE`) pendant le blocage.
- Même `reservationRef` = même blocage (200). Un blocage non confirmé expire, puis est supprimé.
- Montant : toute heure commencée est due, plafond `dailyMaxPrice` par 24 h. Un tarif dont le libellé est le type de la
  place (ex. `ELECTRIC`) est prioritaire, sinon le premier tarif.
- Sans `spotId`, MS3 choisit une place STANDARD, puis ELECTRIC. Une place PMR doit être demandée explicitement.
- Une mesure de capteur en double ou plus ancienne que la dernière est ignorée.
- Fermeture à `23:59` = ouvert jusqu'à minuit. Un jour absent est fermé. Heures en `Africa/Tunis`.
