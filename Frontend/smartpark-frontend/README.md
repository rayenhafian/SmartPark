# SmartPark — Frontend Angular

Interface web du conducteur et de l'administrateur.
Le site n'appelle **que la Gateway** (`http://localhost:8085`) et se connecte avec **Keycloak** (realm `smartpark`,
client public `smartpark-frontend`, flux *authorization code* + PKCE).

| Page | URL | Microservice appelé (via la Gateway) |
|---|---|---|
| Accueil | `/` | MS4 (prochaines réservations) |
| Mon profil et mes véhicules | `/profil` | MS1 `user-service` |
| Parkings | `/parkings` | MS3 `parking-info-service` |
| Réserver | `/reserver/:parkingId` | MS4 → MS1, MS3, MS5 |
| Mes réservations, détail, QR code, annulation | `/reservations`, `/reservations/:id` | MS4 + MS5 |
| Mes paiements et factures | `/paiements` | MS5 `payment-service` |
| Administration (rôle ADMIN) | `/admin` | MS1, MS4, MS5 |

## Lancer en développement
Prérequis : Node.js 22 ou plus récent, et le backend lancé (`docker compose up -d` à la racine du dépôt).
```
cd Frontend/smartpark-frontend
npm install
npm start
```
Ouvrir **http://localhost:4200** (pas 127.0.0.1 : Keycloak n'autorise que `localhost:4200`).
Comptes de développement : `conducteur1 / conducteur1`, `admin / admin`.

## Parcours de démonstration
1. Connexion Keycloak (conducteur1).
2. **Mon profil** : créer le profil conducteur et ajouter un véhicule (MS1).
3. **Parkings** → **Réserver** : choisir la période → la place est bloquée et le paiement créé.
4. **Payer maintenant** : la page sandbox de MS5 s'ouvre dans un onglet → **Payer**.
5. Revenir sur l'onglet SmartPark : la réservation passe toute seule à **Confirmée**
   (MS5 → RabbitMQ → MS4), puis le **QR code** s'affiche.
6. **Annuler** : MS4 demande le remboursement à MS5 → **Mes paiements** affiche « Remboursé ».

## MS3 pas encore livré
Si `/api/parkings` ne répond pas, la page Parkings affiche des **parkings simulés** (bandeau jaune).
MS4 doit alors tourner avec le profil Spring `mock-ms3`. Pour désactiver ce secours :
`parkingsSimulesSiMs3Absent: false` dans `src/environments/environment.ts`.

## Structure
- `src/environments/environment.ts` : adresses de la Gateway et de Keycloak
- `src/app/core/auth.service.ts` : connexion Keycloak (keycloak-js), rôles, déconnexion
- `src/app/core/auth.interceptor.ts` : ajoute `Authorization: Bearer <token>` aux appels à la Gateway
- `src/app/core/api.ts` : un service par microservice (UserApi, ParkingApi, ReservationApi, PaymentApi)
- `src/app/core/models.ts` : formats des réponses (copiés des DTO Java)
- `src/app/pages/` : une page par écran

## Docker
`Dockerfile` (build Node puis nginx). Service à ajouter au `docker-compose.yml` racine :
```yaml
  frontend:
    build: ./Frontend/smartpark-frontend
    container_name: smartpark-frontend
    ports:
      - "4200:80"
    depends_on:
      - api-gateway
```
Le navigateur appelle toujours `localhost:8085` et `localhost:8080` : rien à changer dans le code.
