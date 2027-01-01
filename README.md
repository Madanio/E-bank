# E-Bank (suite)

Micro-services Spring Boot, Angular, Keycloak et Kafka. Toutes les données sont fictives.

## Prérequis

- Java 21, Maven
- Node.js LTS
- Docker Desktop

## Lancement

1. Copier `.env.example` vers `.env` et remplir les trois identifiants Keycloak et les mots de passe de démonstration (8 caractères minimum). Ne jamais commiter `.env`.
2. Démarrer Keycloak et Kafka : `docker compose up -d`
3. Compiler : `mvn -DskipTests package`
4. Démarrer chaque service dans son propre terminal, depuis la racine :

| Service | Commande | Port |
| --- | --- | --- |
| Customer Service | `java -jar customer-service/target/customer-service-0.0.1-SNAPSHOT.jar` | 8056 |
| Ebank Service | `java -jar ebank-service/target/ebank-service-0.0.1-SNAPSHOT.jar` | 8057 |
| Chatbot Service | `java -jar chatbot-service/target/chatbot-service-0.0.1-SNAPSHOT.jar` | 8058 |
| Data Analytics Service | `java -jar data-analytics-service/target/data-analytics-service-0.0.1-SNAPSHOT.jar` | 8059 |
| API Gateway | `java -jar api-gateway/target/api-gateway-0.0.1-SNAPSHOT.jar` | 8888 |

5. Démarrer Angular : `cd frontend`, `npm install`, `npm start`, puis ouvrir http://localhost:4200

## Comptes de démonstration

| Identifiant | Rôle | Mot de passe |
| --- | --- | --- |
| `client1`, `client2` | Client | `DEMO_CLIENT1_PASSWORD`, `DEMO_CLIENT2_PASSWORD` du `.env` |
| `conseiller1` | Conseiller | `DEMO_CONSEILLER1_PASSWORD` du `.env` |

## Scénarios à tester

1. `client1` ouvre « Mes comptes » et ne voit que ses comptes.
2. `conseiller1` ouvre « Opérations » et enregistre un crédit : la ligne du compte apparaît en quelques secondes, sans recharger la page.
3. `conseiller1` enregistre un débit plus grand que le solde : il est refusé et les cumuls ne changent pas.
4. `client1` ouvre « Telegram » et obtient un code (le bot n'est pas encore branché).

## API des opérations

- `POST /operations` (conseiller) : `{"accountId": "...", "type": "DEBIT" ou "CREDIT", "amount": 10.50}`
- `GET /operations?accountId=...&month=2027-01` : conseiller, ou client pour ses propres comptes. Chaque ligne contient `balanceAfter`, le solde après l'opération.
- `GET /analytics/operations?period=DAY` ou `MONTH` (conseiller)

## Limites connues

- Les bases sont en mémoire : comptes, soldes et opérations repartent de zéro à chaque redémarrage d'Ebank Service. Faire alors `docker compose rm -sf kafka`, `docker compose up -d` et redémarrer Data Analytics Service, sinon les anciens cumuls restent affichés.
- Si Kafka est arrêté, l'opération est enregistrée mais son événement est perdu.
