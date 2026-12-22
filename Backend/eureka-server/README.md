# SmartPark — Eureka Server (Discovery Server)

Serveur de découverte partagé par toute l'équipe (chapitre 4).

- Port : 8761 — dashboard : http://localhost:8761
- Lancer : `mvn spring-boot:run` (ou F5 sur `EurekaApplication`)
- À démarrer **avant** les microservices.

| Microservice | Nom dans Eureka | Port |
|---|---|---|
| MS1 User Service | USER-SERVICE | 8081 |
| MS3 Parking Information Service | PARKING-INFO-SERVICE | à fixer |
| MS4 Reservation Service | RESERVATION-SERVICE | à fixer |
| MS5 Payment Service | PAYMENT-SERVICE | à fixer |

Note équipe : le projet est réalisé sur **4 microservices** (MS1, MS3, MS4, MS5) ; MS2 AI Service est ignoré.
Les 4 services utilisent **MySQL**, chacun avec sa propre base (user_db, parking_db, reservation_db, payment_db).

Attention : Keycloak utilise déjà le port 8080.
