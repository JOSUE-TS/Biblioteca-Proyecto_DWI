/**
 * Configuración de producción (ng build). Reemplaza a environment.ts mediante
 * fileReplacements en angular.json. El servidor web debe enrutar '/api' al backend;
 * si el backend está en otro dominio, pon aquí su URL completa (y agrégala a CORS_ORIGENES).
 */
export const environment = {
  production: true,
  apiUrl: '/api',
};
