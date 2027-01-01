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

## À réutiliser dans chaque lot

- **Utilisateur connecté :** `inject(AuthService).user()` donne son nom et ses rôles.
- **Page réservée à un rôle :** `canActivate: [requireRole('CLIENT')]` ou `'CONSEILLER'`, dans
  `app.routes.ts`.
- **Appel d'une API :** utiliser `HttpClient` ou `httpResource` avec `environment.apiUrl`. Le jeton
  est ajouté automatiquement. Exemple dans `accounts/accounts.ts`.
