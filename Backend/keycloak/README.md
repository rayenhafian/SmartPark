# SmartPark — Keycloak (chapitre 8, partie commune)

Serveur d'authentification partagé. **Un seul realm pour toute l'équipe : `smartpark`**, importé
automatiquement depuis `smartpark-realm.json` : tout le monde a exactement les mêmes rôles, clients et comptes.

- Port : **8080** — console d'administration : http://localhost:8080 (`admin` / `admin`)
- Issuer (à mettre dans chaque microservice et dans la Gateway) :
  `http://localhost:8080/realms/smartpark`
- Comptes de **développement uniquement** (mots de passe à ne jamais réutiliser en production).

## Lancer Keycloak
**Avec Docker** (le plus simple) :
```
cd Backend/keycloak
docker compose up -d
```
**Sans Docker** : télécharger Keycloak 26 (zip) sur keycloak.org, le dézipper, copier
`smartpark-realm.json` dans `keycloak-26.x/data/import/`, puis dans `keycloak-26.x/bin` :
```
kc.bat start-dev --import-realm
```
(nécessite Java 17+ ; à la première ouverture de http://localhost:8080, créer l'admin `admin` / `admin`).

Le port 8080 doit être libre : s'il est pris (Oracle XE, Tomcat…), arrêter ce programme
(services Windows `OracleXETNSListener` et `OracleServiceXE`).

## Contenu du realm
| Élément | Valeur |
|---|---|
| Rôles (realm) | `ADMIN`, `USER` (conducteur), `SENSOR` (capteurs) |
| Utilisateurs | `admin`/`admin` (ADMIN, USER) · `conducteur1`/`conducteur1` (USER) · `conducteur2`/`conducteur2` (USER) |
| Client `smartpark-frontend` | public — Angular (Authorization Code) et Postman (mot de passe, *Direct Access Grants*) |
| Client `api-gateway` | confidentiel, secret `gateway-secret-dev` — *Client Credentials* (test de l'atelier), rôle ADMIN |
| Client `smartpark-sensor` | confidentiel, secret `sensor-secret-dev` — *Client Credentials*, rôle SENSOR (MS3) |

Les rôles sont des **rôles de realm** : ils arrivent dans le token sous `realm_access.roles`.
Chaque microservice les transforme en `ROLE_ADMIN`, `ROLE_USER`… (voir `user-service/security/SecurityConfig.java`).

## Obtenir un token
Postman (collection `api-gateway/postman`) : requête **« 0 - Obtenir un token (conducteur1) »** : le token
est copié automatiquement dans la variable `token`.

En ligne de commande :
```
curl -X POST http://localhost:8080/realms/smartpark/protocol/openid-connect/token ^
  -d grant_type=password -d client_id=smartpark-frontend -d username=conducteur1 -d password=conducteur1
```
Client Credentials (atelier) : `grant_type=client_credentials`, `client_id=api-gateway`,
`client_secret=gateway-secret-dev`.
