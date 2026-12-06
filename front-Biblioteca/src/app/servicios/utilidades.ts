import { HttpErrorResponse } from '@angular/common/http';

/**
 * Devuelve el mensaje que envía el backend en {"error": "..."}; si no hay, usa el texto por defecto.
 * Así el usuario ve el motivo exacto (límite de préstamos, multa pendiente, etc.).
 */
export function mensajeError(e: unknown, porDefecto: string): string {
  if (e instanceof HttpErrorResponse) {
    const cuerpo = e.error as { error?: unknown } | string | null;
    if (cuerpo && typeof cuerpo === 'object' && typeof cuerpo.error === 'string' && cuerpo.error) {
      return cuerpo.error;
    }
    if (e.status === 0) return 'No se pudo conectar con el servidor. Verifica que esté activo.';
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
