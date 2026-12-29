/**
 * Adresses utilisées par le site.
 * Toutes les API passent par la Gateway (8085) : le site ne connaît aucun port de microservice.
 */
export const environment = {
  gatewayUrl: 'http://localhost:8085',
  keycloak: {
    url: 'http://localhost:8080',
    realm: 'smartpark',
    clientId: 'smartpark-frontend', // client public du realm (PKCE)
  },
  /**
   * Tant que MS3 (parking-info-service) n'est pas livré, la page Parkings affiche des parkings
   * simulés si l'API ne répond pas. MS4 doit alors tourner avec le profil Spring "mock-ms3".
   */
  parkingsSimulesSiMs3Absent: true,
};
