# Architecture E-Bank — Parcours des demandes de crédit

Le diagramme distingue les deux parcours de dépôt. Les autres modules
du projet (opérations, Kafka et relevés) sont représentés comme intégrations
du groupe, pas comme des fonctionnalités réalisées par Yahya.

```mermaid
flowchart LR
    KC["Keycloak<br/>OIDC / OAuth 2.0<br/>CLIENT · CONSEILLER · CREDIT_MCP"]
    U["Client (Angular)"]
    C["Conseiller (Angular)"]
    T["Client (Telegram)"]
    AG["API Gateway<br/>8888"]
    BOT["Chatbot Service<br/>8061 — association + confirmation"]
    MCP["Serveur MCP<br/>/mcp<br/>2 outils"]
    API["Credit API<br/>/credits"]
    DOMAIN["CreditService<br/>validation · référence · décision"]
    DB[("Base crédit H2<br/>Demandes · statuts · dates")]
    DASH["Dashboard conseiller<br/>Eissa"]
    CUSTOMER["Customer Service<br/>8056"]
    BANK["Ebank Service<br/>8057"]
    EVENTS["Kafka + Analytics<br/>8059 — Ilyass"]
    BATCH["Batch + Relevés<br/>8060 — Eissa"]

    U -->|"1. Connexion"| KC
    C -->|"1. Connexion"| KC
    U -->|"2. POST /credits (JWT)"| AG
    U -->|"GET /credits/me"| AG
    C -->|"GET /credits + PATCH décision"| AG
    AG -->|"JWT signé inchangé"| API
    T -->|"Montant, durée, confirmation"| BOT
    U -. "Associe compte Telegram" .-> BOT
    BOT -->|"Client credentials"| KC
    BOT -->|"POST JSON-RPC + JWT technique<br/>subject lié + confirmation"| MCP
    API --> DOMAIN
    MCP --> DOMAIN
    DOMAIN --> DB
    DB -. "Référence + statut" .-> DOMAIN
    DOMAIN -. "Réponse" .-> API
    DOMAIN -. "Réponse" .-> MCP
    MCP -. "Référence" .-> BOT
    BOT -. "Référence Telegram" .-> T
    DASH -->|"GET /credits?from=&to="| AG
    AG --> CUSTOMER
    AG --> BANK
    BANK -. "Opérations" .-> EVENTS
    BANK -. "Opérations du mois" .-> BATCH
```

## Séquence de dépôt Angular

```mermaid
sequenceDiagram
    actor Client
    participant Angular
    participant Keycloak
    participant Gateway
    participant Credit as Credit-Service
    participant DB as Base Crédit

    Client->>Angular: Connexion
    Angular->>Keycloak: OIDC (Authorization Code + PKCE)
    Keycloak-->>Angular: Access token (sub, rôle, audience)
    Client->>Angular: Montant, durée, confirmation
    Angular->>Gateway: POST /credits (+ Bearer JWT)
    Gateway->>Gateway: Vérifier JWT
    Gateway->>Credit: Transmettre JWT et montant/durée
    Credit->>Credit: Vérifier JWT + CLIENT, extraire sub
    Credit->>DB: Insérer référence unique, ANGULAR, EN_ATTENTE
    DB-->>Credit: Demande enregistrée
    Credit-->>Gateway: 201, référence, statut
    Gateway-->>Angular: Demande enregistrée
```

## Séquence de dépôt Telegram (après association Angular)

```mermaid
sequenceDiagram
    actor Client
    participant Bot as Chatbot Service
    participant Link as Association Telegram
    participant KC as Keycloak
    participant MCP as Credit MCP
    participant Credit as CreditService
    participant DB as Base Crédit

    Client->>Bot: Ouvrir une demande
    Bot->>Link: Résoudre Telegram ID en sub vérifié
    Link-->>Bot: sub Keycloak associé
    Bot->>Client: Récapituler montant et durée
    alt Client confirme explicitement
        Bot->>KC: Jeton du client technique confidentiel
        KC-->>Bot: JWT CREDIT_MCP + audience ebank-api
        Bot->>MCP: tools/call deposer_demande_credit
        Note over Bot,MCP: En-têtes fiables: sub lié + confirmation
        MCP->>MCP: Vérifier JWT, rôle, azp, contexte et arguments
        MCP->>Credit: submit(sub, montant, durée, TELEGRAM)
        Credit->>DB: Insérer référence, TELEGRAM, EN_ATTENTE
        DB-->>Credit: Demande enregistrée
        Credit-->>MCP: Référence
        MCP-->>Bot: Résultat MCP
        Bot-->>Client: Référence de la demande
    else Abandon ou refus de confirmer
        Note over Bot,DB: Aucun appel de dépôt, aucune écriture
    end
```

Le conseiller utilise ensuite la **même API** pour les demandes des deux
canaux, et la base conserve l'état final, le motif et l'instant de décision.
Le verrou de base empêche deux conseillers de traiter simultanément une
même demande. Le client consulte uniquement les demandes dont le sub
correspond à son jeton.

## Intégration du groupe

- Port 8058 réservé au Credit-Service selon le cahier des charges.
  Le port 8058 utilisé temporairement par le chatbot dans sa branche doit
  être déplacé au 8061 par Madani lors de l'intégration.
- Le rôle CREDIT_MCP et le client technique confidentiel sont à configurer
  dans Keycloak par A2 suivant [le contrat MCP](../credit-service/MCP.md).
- Le service Credit-Service ne publie pas son endpoint /mcp vers Angular.
  Le chatbot l'appelle directement côté serveur.
- La route Gateway utilise une adresse configurable ; Eissa peut l'adapter
  à Discovery conformément à D1.
