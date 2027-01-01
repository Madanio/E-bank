# Credit-Service — Partie B (Yahya Barkaoui)

Microservice Spring Boot, port 8058, base H2 persistante indépendante.
L'API REST sert Angular, et le serveur MCP interne sert Telegram. Les deux
utilisent exactement le même service de validation et le même référentiel.

## Démarrage local

À la racine du dépôt, configurer .env à partir de .env.example (comptes
de démonstration uniquement), puis lancer Keycloak :

```bash
docker compose up -d keycloak
./mvnw -pl credit-service spring-boot:run
```

Dans un deuxième terminal :

```bash
./mvnw -pl api-gateway spring-boot:run
```

Dans un troisième terminal :

```bash
cd frontend
npm ci
npm start
```

Sur Windows, remplacer `./mvnw` par `mvnw.cmd` (ou `./mvnw.cmd` dans PowerShell).
Le Credit-Service nécessite JDK 21, Keycloak accessible sur
`http://localhost:8180/realms/ebank`, et un jeton dont l'audience est
`ebank-api`. Angular communique avec la Gateway à l'adresse
`http://localhost:8888`, pas avec le service directement.

| Variable | Valeur locale par défaut |
|---|---|
| CREDIT_SERVICE_PORT | 8058 |
| CREDIT_SERVICE_URI (Gateway) | http://localhost:8058 |
| CREDIT_DB_URL | jdbc:h2:file:./data/credit-db |
| CREDIT_DB_USER | sa |
| CREDIT_DB_PASSWORD | vide (démo locale uniquement) |
| KEYCLOAK_ISSUER_URI | http://localhost:8180/realms/ebank |
| CREDIT_MCP_CLIENT_ID | ebank-chatbot |

La base locale est ignorée par Git ; en dehors de la démonstration, utiliser
des identifiants et un stockage adaptés, gérés hors du dépôt.

## Contrat REST (Gateway : /credits)

| Méthode et chemin | Rôle | Fonction |
|---|---|---|
| POST /credits | CLIENT | Déposer via Angular |
| GET /credits/me | CLIENT | Liste de ses demandes (Angular + Telegram) |
| GET /credits/me/{reference} | CLIENT | Détails d'une demande personnelle |
| GET /credits/{reference} | CLIENT / CONSEILLER | Ses propres détails ou tous pour conseiller |
| GET /credits?from=&to= | CONSEILLER | Toutes les demandes, période optionnelle |
| PATCH /credits/{reference}/decision | CONSEILLER | Accepter ou refuser une fois |

Dépôt : `{"amount":25000.50,"durationMonths":24}` (montant positif,
2 décimales maximum, durée entière de 1 à 360 mois). Une demande créée
renvoie HTTP 201, la référence et le statut EN_ATTENTE. Le client et le canal
sont déterminés exclusivement par le serveur.
Décision : `{"status":"ACCEPTEE","reason":"Dossier complet"}` ou REFUSEE.
Motif obligatoire (1000 caractères max). Une seconde décision retourne 409.
Les références hors périmètre d'un client retournent 404, sans révéler leur
existence. Les droits insuffisants retournent 403.

Les objets de réponse exposent `reference`, `customerId` (sub Keycloak),
`amount`, `durationMonths`, `channel`, `status`, `reason`,
`submittedAt`, `decidedAt`. Les dates sont des instants ISO UTC.

### Contrat pour Eissa (tableau de bord conseiller)

Utiliser GET /credits avec un access token CONSEILLER. Paramètres
`from` inclusif et `to` exclusif au format ISO-8601 UTC, par exemple
`from=2026-12-01T00:00:00Z&to=2027-01-01T00:00:00Z`. Le filtre porte sur
submittedAt et inclut les deux canaux. Compter les trois statuts ; calculer
la moyenne de decidedAt − submittedAt pour les seules demandes traitées.
Une requête CLIENT vers cette liste retourne 403.

## Contrat MCP (Madani)

Voir [MCP.md](MCP.md) pour le rôle technique Keycloak, le contexte fiable
de l'association Telegram, le protocole et les commandes de test.
Le chatbot doit utiliser 8061 pour éviter le conflit de port avec le crédit.

## Scénarios de recette

1. client1 se connecte, crée une demande (le dépôt demande confirmation) et
   récupère sa référence ; elle apparaît dans « Mes demandes ».
2. Créer une autre demande via MCP après confirmation, avec le sub de client1.
   Les deux références apparaissent dans Angular, avec les canaux distincts.
3. client2 ne voit aucune demande de client1 ; un GET direct de sa référence
   retourne 404.
4. conseiller1 ouvre « Traitement des demandes », choisit Accepter ou Refuser
   et saisit un motif. La décision apparaît ensuite chez client1.
5. Rejouer une décision déjà enregistrée : 409. Un client ne peut pas décider.
6. Une demande MCP non confirmée retourne isError: true et ne crée rien.
7. Le second outil MCP affiche uniquement les statuts du client associé.

Tests automatisés backend :

```bash
./mvnw -pl credit-service test
```

Vérification Angular :

```bash
cd frontend
npm ci
npm run build
npm test -- --watch=false
```

Schéma général et séquences : [architecture-credit.md](../docs/architecture-credit.md).
