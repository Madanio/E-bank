export const environment = {
  /** API Gateway : seule adresse à laquelle le jeton est envoyé. */
  apiUrl: 'http://localhost:8888',
  /** Nom du bot sans @, par exemple 'EbankDemoBot'. Vide : le lien direct vers le bot est masqué. */
  telegramBot: '',
  keycloak: {
    url: 'http://localhost:8180',
    realm: 'ebank',
    clientId: 'ebank-web',
  },
};
