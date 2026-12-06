/**
 * Configuración de desarrollo (ng serve).
 * '/api' pasa por el proxy de proxy.conf.json, que lo redirige a http://localhost:8080.
 */
export const environment = {
  production: false,
  apiUrl: '/api',
};
