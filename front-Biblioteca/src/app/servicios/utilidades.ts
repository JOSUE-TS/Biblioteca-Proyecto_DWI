import { HttpErrorResponse } from '@angular/common/http';

export const MENSAJES_HTTP = {
  sinConexion: 'No se pudo conectar con el servidor. Verifica que esté activo.',
  sinPermiso: 'No tienes permiso para esta acción.',
  noEncontrado: 'No se encontró el recurso.',
  errorServidor: 'Ocurrió un error en el servidor. Inténtalo más tarde.',
} as const;

/**
 * Mensaje para mostrar al usuario según la respuesta de la API:
 * - 0 (o 502/503/504 del proxy): el servidor no responde.
 * - 403, 404 y 5xx: mensajes fijos.
 * - Cualquier otro (400, 401, 409…): el campo "error" que envía el backend, que explica el motivo
 *   exacto (límite de préstamos, multa pendiente, DNI repetido…). Si no viene, el texto por defecto.
 */
export function mensajeError(e: unknown, porDefecto: string): string {
  if (!(e instanceof HttpErrorResponse)) return porDefecto;
  if (e.status === 0 || e.status === 502 || e.status === 503 || e.status === 504) {
    return MENSAJES_HTTP.sinConexion;
  }
  if (e.status === 403) return MENSAJES_HTTP.sinPermiso;
  if (e.status === 404) return MENSAJES_HTTP.noEncontrado;
  if (e.status >= 500) return MENSAJES_HTTP.errorServidor;
  const cuerpo = e.error as { error?: unknown } | string | null;
  if (cuerpo && typeof cuerpo === 'object' && typeof cuerpo.error === 'string' && cuerpo.error) {
    return cuerpo.error;
  }
  return porDefecto;
}

/** Fecha local de hoy (+ días) en formato yyyy-MM-dd, sin desfase por zona horaria. */
export function fechaLocal(diasExtra = 0): string {
  const d = new Date();
  d.setDate(d.getDate() + diasExtra);
  d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
  return d.toISOString().slice(0, 10);
}

/** Formato de moneda en soles: S/ 12.50 */
export function soles(valor: number | null | undefined): string {
  return `S/ ${Number(valor ?? 0).toFixed(2)}`;
}

/** Números de página a mostrar en el paginador (máx. 7, con huecos marcados como -1). */
export function paginasVisibles(actual: number, total: number): number[] {
  if (total <= 7) return Array.from({ length: total }, (_, i) => i);
  const paginas = new Set([0, total - 1, actual - 1, actual, actual + 1]);
  const ordenadas = [...paginas].filter((p) => p >= 0 && p < total).sort((a, b) => a - b);
  const resultado: number[] = [];
  ordenadas.forEach((p, i) => {
    if (i > 0 && p - ordenadas[i - 1] > 1) resultado.push(-1);
    resultado.push(p);
  });
  return resultado;
}
