# SmartPark — Docker (chapitre 9)

Toute l'application démarre avec **une seule commande**, depuis la racine du dépôt.

## Prérequis
- Docker Desktop (Windows : https://www.docker.com/products/docker-desktop/ — WSL 2 activé).
- Ports libres sur le PC : 8080 (Keycloak), 8081 à 8085, 8761, 5672, 15672, 3307.
  Arrêter avant : Keycloak lancé à la main (kc.bat), les microservices lancés dans VS Code,
  Oracle XE (services `OracleXETNSListener`, `OracleServiceXE`).
  Le MySQL de XAMPP peut rester allumé : le MySQL Docker est exposé sur **3307**.

## Lancer
```
docker compose up -d --build                  # infrastructure + Eureka + MS1 + Gateway
docker compose --profile full up -d --build   # + MS3, MS4, MS5 (quand leur Dockerfile existe)
docker compose ps                             # état des conteneurs
docker compose logs -f user-service           # logs d'un service
docker compose down                           # arrêter (les bases sont conservées)
docker compose down -v                        # arrêter et effacer les bases
```
Le premier `--build` télécharge Maven et les dépendances : compter plusieurs minutes.

## Conteneurs
| Service | Image | Port PC | Remarque |
|---|---|---|---|
| mysql | mysql:8.0 | 3307 | une base par service (user_db, parking_db, reservation_db, payment_db) |
| keycloak | keycloak:26.0 | 8080 | realm `smartpark` importé depuis `Backend/keycloak` |
| rabbitmq | rabbitmq:3-management | 5672, 15672 | interface web guest / guest |
| eureka-server | smartpark/eureka-server:1.0 | 8761 | |
| user-service (MS1) | smartpark/user-service:1.0 | 8081 | |
| parking-info-service (MS3) | smartpark/parking-info-service:1.0 | 8082 | profil `full` |
| reservation-service (MS4) | smartpark/reservation-service:1.0 | 8083 | profil `full` |
| payment-service (MS5) | smartpark/payment-service:1.0 | 8084 | profil `full` |
| api-gateway | smartpark/api-gateway:1.0 | 8085 | point d'entrée unique |

Dans le réseau Docker, `localhost` désigne le conteneur lui-même : les services se joignent par leur **nom**
(`mysql`, `eureka-server`, `keycloak`, `rabbitmq`). Le `docker-compose.yml` passe ces adresses par
variables d'environnement (`SPRING_DATASOURCE_URL`, `EUREKA_CLIENT_SERVICEURL_DEFAULTZONE`…) :
**aucun application.yml n'est modifié**, le projet tourne toujours aussi en local.

Keycloak : le token est demandé par Postman à `localhost:8080`, donc son émetteur (`iss`) est
`http://localhost:8080/realms/smartpark`. Les conteneurs vérifient cet émetteur mais téléchargent
les clés via `http://keycloak:8080/...` (`JWT_JWK_SET_URI`).

## Dockerfile (un par microservice)
Build en deux étapes : Maven compile le projet dans le conteneur (pas besoin de Maven sur le PC),
puis seul le `.jar` est copié dans une image Java 17 légère. Modèle : `Backend/user-service/Dockerfile`
(changer seulement `EXPOSE`).

## Docker Hub
```
docker login
$env:DOCKERHUB_USER="<ton-identifiant-docker-hub>"      # PowerShell (cmd : set DOCKERHUB_USER=...)
docker compose build
docker compose push eureka-server user-service api-gateway
```
(ne pas pousser mysql, keycloak, rabbitmq : ce sont des images officielles.)
Les images deviennent `<identifiant>/user-service:1.0`, etc.
