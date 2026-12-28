export const environment = {
  /** API Gateway : seule adresse à laquelle le jeton est envoyé. */
  apiUrl: 'http://localhost:8888',
  keycloak: {
    url: 'http://localhost:8180',
    realm: 'ebank',
    clientId: 'ebank-web',
  },
};
