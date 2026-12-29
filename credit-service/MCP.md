# Contrat MCP : intégration chatbot (Madani)
 
Le Credit-Service utilise le transport MCP **Streamable HTTP, JSON-RPC 2.0**,
endpoint interne `http://localhost:8058/mcp` (port configurable).
Le protocole de référence est le 2025-06-18. Pas de session SSE : chaque
appel est indépendant et vérifie son jeton ; GET/DELETE renvoient 405.

## Keycloak (A2 à coordonner)
 
Configurer un client **confidentiel et uniquement service-account** nommé
`ebank-chatbot` (ou renseigner `CREDIT_MCP_CLIENT_ID`). Lui attribuer le rôle
realm **CREDIT_MCP** exclusivement, et ajouter à son access token l'audience
`ebank-api`. Désactiver Standard Flow et Direct Access Grants pour ce client.
Le service vérifie la signature, l'issuer, l'audience, le rôle et `azp`.
Ne pas attribuer CREDIT_MCP aux utilisateurs ou autres services. Garder le
secret dans .env (non commité). Utiliser HTTPS en dehors de localhost.

## Intégration côté serveur Telegram

1. Vérifier l'utilisateur Telegram et résoudre son identifiant Keycloak via
   `TelegramLinkService.findKeycloakId(telegramUserId)`. Refuser s'il n'existe pas.
2. Pour le dépôt, collecter montant et durée, les récapituler et attendre
   une réponse explicite. Après une interruption, ne pas appeler le dépôt.
3. Construire la requête MCP dans le code serveur, avec le jeton technique et
   ces en-têtes, hors des arguments accessibles à l'agent IA :
   - `X-Customer-Subject` : identifiant résolu par l'association vérifiée.
   - `X-Credit-Confirmed: true` : uniquement si la confirmation vient d'être
     reçue pour **ces valeurs** ; ne jamais laisser le LLM définir cet en-tête.
4. Ne pas conserver ni partager ces en-têtes entre conversations. Après dépôt,
   consommer l'étape de confirmation dans l'état du chatbot afin de ne pas
   rejouer la demande. Afficher la référence renvoyée.
   
L'API est volontairement interne et non routée par la Gateway. Aucun
identifiant client n'est exposé dans les schémas des outils. Les deux canaux
utilisent le même service de validation et la même base. L'identité Telegram
est une assertion de confiance provenant exclusivement du chatbot autorisé ;
la sécurité du client technique et de l'association est donc critique.

## Vérification via un client MCP HTTP

Dans Bash, après avoir défini les variables `MCP_TOKEN` (access token technique)
et `CUSTOMER_SUB` (sub réel de client1), sans les commiter :

```bash
mcp() {
  curl -sS http://localhost:8058/mcp \
    -H "Authorization: Bearer $MCP_TOKEN" \
    -H "Content-Type: application/json" \
    -H "Accept: application/json, text/event-stream" \
    -H "MCP-Protocol-Version: 2025-06-18" \
    -H "X-Customer-Subject: $CUSTOMER_SUB" "$@"
}
mcp -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-06-18","capabilities":{},"clientInfo":{"name":"test","version":"1"}}}'
mcp -d '{"jsonrpc":"2.0","method":"notifications/initialized"}'
mcp -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
# Refus, aucune écriture (pas de confirmation)
mcp -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"deposer_demande_credit","arguments":{"amount":25000,"durationMonths":24}}}'
# Déposer, seulement après confirmation simulée par le test
mcp -H 'X-Credit-Confirmed: true' -d '{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"deposer_demande_credit","arguments":{"amount":25000,"durationMonths":24}}}'
mcp -d '{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"consulter_statuts_credit","arguments":{}}}'
```

Le résultat contient `content[0].text` (JSON) et `structuredContent`.
En cas d'erreur fonctionnelle, `isError` vaut true.
