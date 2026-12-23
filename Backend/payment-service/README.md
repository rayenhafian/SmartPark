# SmartPark — MS5 Payment Service

Spring Boot 3.3 / Java 17 / Spring Data JPA / MySQL / RabbitMQ. Implémente la section 5.5 de la documentation SmartPark
(même stack et mêmes conventions que MS1).

## Lancer dans VS Code
1. Installer le « Extension Pack for Java » et le « Spring Boot Extension Pack ».
2. MySQL : démarrer MySQL dans XAMPP (port 3306). Par défaut le service se connecte avec `root` sans mot de passe et crée
   `payment_db` tout seul. Autre compte : variables `DB_USER` / `DB_PASSWORD`.
   Avec Docker : voir la section « Chapitre 9 » (docker-compose.yml à la racine du dépôt).
3. RabbitMQ sur `localhost:5672`. Le service démarre aussi sans RabbitMQ :
   les événements sont alors republiés automatiquement quand il revient.
4. Keycloak : realm partagé `smartpark` (`Backend/keycloak`, voir « Chapitre 8 »). Variable `KEYCLOAK_ISSUER_URI` si l'URL diffère.
5. F5 (« PaymentServiceApplication ») ou `./mvnw spring-boot:run`.
   Sans MySQL : `./mvnw spring-boot:run -Dspring-boot.run.profiles=h2`.

Le service écoute sur http://localhost:8084 et s'enregistre dans Eureka sous le nom `payment-service`
(lancer d'abord `Backend/eureka-server`, dashboard http://localhost:8761). Tests : `./mvnw test` (H2, fournisseur et RabbitMQ simulés).
Voir `requests.http` pour tester l'API à la main.

## Paiement sandbox (simulateur intégré)
Par défaut MS5 utilise un **fournisseur simulé** exposé sur `/sandbox` (aucun argent réel, aucune carte).
Parcours de démonstration :
1. `POST /api/payments` → la réponse contient `checkoutUrl`.
2. Ouvrir `checkoutUrl` dans le navigateur → bouton **Payer** ou **Refuser le paiement**.
3. Le simulateur envoie un webhook signé HMAC à `POST /api/payments/webhook`.
4. MS5 vérifie la signature, la référence et le montant, met à jour le paiement, émet la facture et publie
   `PaymentSucceeded` ou `PaymentFailed` dans RabbitMQ.

Pour brancher un vrai fournisseur sandbox : `PAYMENT_SIMULATOR_ENABLED=false`, `PAYMENT_PROVIDER_URL=...`
et adapter `provider/HttpPaymentProviderClient`.

| Variable | Défaut | Rôle |
|---|---|---|
| `PAYMENT_WEBHOOK_SECRET` | `dev-webhook-secret-change-me` | Secret HMAC du webhook (à changer hors dev) |
| `PAYMENT_PROVIDER_URL` | `http://localhost:8084/sandbox` | URL du fournisseur |
| `PAYMENT_SIMULATOR_ENABLED` | `true` | Active le fournisseur simulé |
| `RABBIT_HOST` / `RABBIT_USER` / `RABBIT_PASSWORD` | `localhost` / `guest` / `guest` | RabbitMQ |
| `EUREKA_ENABLED` | `true` | Enregistrement dans l'Eureka Server de l'équipe (`EUREKA_URL`, défaut `http://localhost:8761/eureka`) |
| `CONFIG_ENABLED` | `false` | Config Server |

## API (doc 5.5.3)
| Méthode | URI | Appelant | Codes |
|---|---|---|---|
| POST | `/api/payments` | MS4 | 201, 200 (déjà initié), 400, 401, 403, 409, 503 |
| POST | `/api/payments/{paymentRef}/refunds` | MS4 | 201, 400, 401, 404, 409, 503 |
| GET | `/api/payments/{paymentRef}` | conducteur / admin | 200, 401, 403, 404 |
| GET | `/api/payments/me` | conducteur | 200, 401 |
| GET | `/api/payments/{paymentRef}/invoice` | conducteur / admin | 200, 401, 403, 404, 409 |
| GET | `/api/payments` | admin | 200, 401, 403 |
| POST | `/api/payments/webhook` | fournisseur (signature HMAC, sans JWT) | 200, 400, 401, 404 |

La Gateway ne doit router que les GET (consultation). Initiation et remboursement sont appelés par MS4 via OpenFeign
avec le token du conducteur, ou avec le compte de service Keycloak du client `api-gateway` (rôle `ADMIN`)
(ex. remboursement déclenché par une tâche planifiée de MS4).

## Chapitre 5 : documentation OpenAPI / Swagger
Ordre de lancement : XAMPP MySQL → Eureka (8761) → payment-service (8084) → Gateway (8085).

| URL | Contenu |
|---|---|
| http://localhost:8084/swagger-ui.html | Swagger UI de MS5 (tous les endpoints, y compris ceux réservés à MS4) |
| http://localhost:8084/v3/api-docs | Contrat OpenAPI JSON de MS5 |
| http://localhost:8085/swagger-ui.html | Portail unifié de la Gateway : choisir **payment-service** en haut à droite |
| http://localhost:8085/payment-service/v3/api-docs | Contrat de MS5 relayé par la Gateway |

- Bouton **Authorize** : coller le JWT Keycloak (schéma `bearerAuth`). Le webhook n'en a pas besoin (signature `X-Signature`).
- Serveur OpenAPI `/` : depuis le portail 8085, « Try it out » passe par la Gateway (même origine, pas de CORS).
- Par la Gateway, seuls les **GET** `/api/payments/**` et le **POST** `/api/payments/webhook` sont routés.
  `POST /api/payments` (initiation) et `POST /api/payments/{paymentRef}/refunds` sont réservés à MS4 (OpenFeign) :
  les tester depuis http://localhost:8084/swagger-ui.html.
- Le simulateur `/sandbox` est un outil de démonstration, volontairement absent du contrat (`@Hidden`).
- Vérification du routage : http://localhost:8085/api/payments/me sans token → **401**.

## Chapitre 6 : communication synchrone (OpenFeign)
- MS5 → MS1 : `client/UserServiceClient` (`@FeignClient(name = "user-service")`) appelle
  `GET /api/users/keycloak/{keycloakId}/validation` **par son nom Eureka**, sans URL ni port en dur.
- Utilisé à l'initiation d'un paiement (`service/DriverVerifier`) : un conducteur inexistant ou désactivé → **403**,
  aucun paiement créé. Contrôle complémentaire de celui de MS4.
- Le JWT de la requête est transmis à MS1 (`client/FeignConfig`). Appel par ADMIN ou compte de service :
  pas de contrôle (MS1 n'autorise que le conducteur lui-même, et MS4 a déjà validé).
- Délais : connexion 2 s, réponse 5 s. MS1 injoignable → **503**, le conducteur n'est jamais considéré valide par défaut.
- Désactivable : `PAYMENT_DRIVER_CHECK_ENABLED=false` (ex. tester MS5 seul, sans MS1).
- Test : lancer Eureka, user-service (8081) puis MS5 ; un `POST /api/payments` avec le token d'un conducteur
  sans profil MS1 retourne 403, la console de MS5 affiche « Conducteur ... validé par user-service » sinon.

## Chapitre 7 : communication asynchrone (RabbitMQ)
- MS5 est **producteur** : après l'enregistrement du résultat, il publie `PaymentSucceeded` / `PaymentFailed`
  sur l'exchange topic `smartpark.payment.events` (clés `payment.succeeded` / `payment.failed`), en JSON.
- Files déclarées par MS5 : `reservation.payment-events` (MS4, avec DLQ `reservation.payment-events.dlq`)
  et `ai.payment-events` (MS2).
- Fiabilité : publisher confirms (`eventPublished = true` seulement après accusé du broker) et republication planifiée
  si RabbitMQ est indisponible : aucun résultat perdu. `eventId` déterministe pour dédoublonner côté consommateur.
- Vérifier : console http://localhost:15672 (guest / guest) → Queues → `reservation.payment-events` reçoit un message
  après un paiement (bouton « Payer » du simulateur).

## Chapitre 8 : sécurité Keycloak
- Realm partagé `smartpark` (`Backend/keycloak/smartpark-realm.json`) : rôles `ADMIN`, `USER`, `SENSOR`.
  Comptes de dev : `admin/admin`, `conducteur1/conducteur1`, `conducteur2/conducteur2`.
- MS5 est un OAuth2 Resource Server : `issuer-uri` = `${KEYCLOAK_ISSUER_URI:http://localhost:8080/realms/smartpark}`,
  rôles lus dans `realm_access.roles` → `ROLE_ADMIN`, `ROLE_USER`… (même converter que MS1).
- Règles : un conducteur ne voit que ses paiements (`sub` = `driverKeycloakId`, sinon 403) ;
  `GET /api/payments` → `@PreAuthorize("hasRole('ADMIN')")` ; appels de service (MS4 sans token conducteur) :
  compte de service du client `api-gateway` (rôle `ADMIN`).
- Publics : `POST /api/payments/webhook` (signature HMAC), Swagger, `GET /actuator/health|info|metrics`.
  Le reste d'Actuator est réservé à `ADMIN`.
- La Gateway rejette déjà toute requête sans JWT (401) ; MS5 revérifie le token.
- Test Postman : collection `Backend/api-gateway/postman`, « 0 - Keycloak » → « Obtenir un token (conducteur1) »,
  puis `GET http://localhost:8085/api/payments/me` → 200 (liste vide au départ). Sans token → 401.

## Chapitre 9 : Docker
MS5 est lancé par le `docker-compose.yml` **à la racine du dépôt** (profil `full`), avec MySQL, Keycloak,
RabbitMQ, Eureka et la Gateway. Il n'y a plus de docker-compose dans ce dossier.

```
docker compose --profile full up -d --build      # depuis la racine du dépôt
docker compose logs -f payment-service
```
- Image : `Dockerfile` en deux étapes (Maven compile dans le conteneur, puis JRE 17 seul), port **8084**.
- Le compose passe les adresses Docker par variables d'environnement (`SPRING_DATASOURCE_URL` → `mysql:3306/payment_db`,
  `SPRING_RABBITMQ_HOST` → `rabbitmq`, Eureka, Keycloak) : `application.yml` reste valable en local.
- Simulateur : la page de paiement reste sur http://localhost:8084/sandbox/... (`PAYMENT_SIMULATOR_PUBLIC_URL`),
  même quand MS4 appelle MS5 par son nom de conteneur.

## Pour MS4 (Nour) et MS2 : événements RabbitMQ
Exchange topic **`smartpark.payment.events`**, messages JSON :

| Routing key | Type (`eventType`) | File MS4 | File MS2 |
|---|---|---|---|
| `payment.succeeded` | `PaymentSucceeded` | `reservation.payment-events` | `ai.payment-events` |
| `payment.failed` | `PaymentFailed` | `reservation.payment-events` | `ai.payment-events` |

```json
{
  "eventId": "evt-PAY-20261121-7K3QZ9-S",
  "eventType": "PaymentSucceeded",
  "paymentRef": "PAY-20261121-7K3QZ9",
  "reservationRef": "3f1b9c52-7a0e-4d6b-8c3a-91e2f5a7b410",
  "driverKeycloakId": "b7c1e0a4-5d2f-4c1e-9a3b-0f6d8e2a1c77",
  "amount": 9.0,
  "currency": "TND",
  "status": "SUCCEEDED",
  "failureReason": null,
  "occurredAt": "2026-11-21T08:21:43"
}
```
- MS5 déclare les files ; MS4 et MS2 les consomment **sans les redéclarer avec d'autres arguments**.
- `reservation.payment-events` a une DLQ : `reservation.payment-events.dlq` (messages non traitables, doc 5.4.4).
- Un même événement peut être republié : dédoublonner sur `eventId` (aussi dans `messageId`).
- `failureReason` pour PaymentFailed : `DECLINED`, `EXPIRED`, `PROVIDER_UNAVAILABLE`, `AMOUNT_MISMATCH`.

## Règles de la doc couvertes
- Idempotence de l'initiation sur `reservationRef` (200 avec le paiement existant).
- Fournisseur : connexion 3 s, réponse 10 s, pas de nouvelle tentative de l'initiation ; injoignable → FAILED,
  PaymentFailed, 503.
- Webhook : signature HMAC vérifiée avant tout traitement (401 sinon), doublon `webhookEventId` ignoré (200),
  `providerReference` inconnue → 404, montant différent → FAILED + anomalie journalisée.
- Facture émise uniquement après succès ; remboursements partiels dans la limite du montant payé (409 sinon).
- Événements publiés après l'enregistrement du statut ; `eventPublished = false` → republication planifiée.
- Tâche planifiée : interroge le fournisseur pour les paiements PENDING depuis 5 min, FAILED (EXPIRED) après 15 min ;
  remboursements PENDING retentés, FAILED après 5 échecs et signalés (log `ALERTE ADMIN`).
- Paiement réussi après expiration : accepté et publié en PaymentSucceeded, MS4 demande le remboursement.
- Aucune donnée de carte bancaire reçue ni stockée ; un paiement n'est jamais supprimé.

## Structure
- `entity/` Payment, PaymentTransaction (« Transaction » de la doc), Invoice, Refund
- `repository/` Spring Data JPA
- `service/` PaymentService (initiation, remboursement, consultation), PaymentResultService (résultat, facture),
  WebhookService
- `client/` client OpenFeign de user-service (chapitre 6)
- `provider/` client HTTP du fournisseur ; `sandbox/` fournisseur simulé
- `messaging/` topologie RabbitMQ et publication des événements
- `scheduler/` reprises planifiées
- `security/` JWT Keycloak (realm_access → ROLE_xxx), règle « sub = driverKeycloakId », signature HMAC
- `exception/` format d'erreur JSON commun (timestamp, status, error, message, path)
