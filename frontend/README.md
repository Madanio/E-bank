# E-Bank : application Angular

Prérequis : Node.js LTS, et Keycloak démarré depuis la racine du projet (`docker compose up -d`).

```
npm install
npm start
```

L'application s'ouvre sur http://localhost:4200. Le port est imposé par la configuration Keycloak.

| Commande                    | Rôle                  |
| --------------------------- | --------------------- |
| `npm test -- --watch=false` | Tests                 |
| `npm run build`             | Version de production |

## Un dossier par lot

| Dossier dans `src/app` | Lot                                           |
| ---------------------- | --------------------------------------------- |
| `security-telegram`    | A : connexion, protection des pages, Telegram |
| `credit`               | B : demandes de crédit                        |
| `analytics-statements` | C : analyse des opérations, relevés           |

`AuthService` (dossier `security-telegram`) donne l'utilisateur connecté et ses rôles aux trois lots.
