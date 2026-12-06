export interface Categoria {
  id: number;
  nombre: string;
  /** Jackson envía null (no omite el campo) cuando el valor no está registrado. */
  descripcion?: string | null;
}
export interface Libro {
  id: number;
  titulo: string;
  autor: string;
  editorial?: string | null;
  isbn?: string | null;
  anioPublicacion?: number | null;
  disponible: boolean;
  ejemplaresTotales: number;
  ejemplaresDisponibles: number;
  /** /libros/{id}/portada?v=... (la imagen está en MySQL) o null si no tiene portada. */
  portadaUrl?: string | null;
  tienePortada: boolean;
  categoria?: Categoria | null;
}
export interface Usuario {
  id: number;
  nombre: string;
  apellido: string;
  codigo: string;
  /** Documento de identidad (8 dígitos). Obligatorio para lectores. */
  dni?: string | null;
  email: string;
  rol: 'ADMIN' | 'LECTOR';
}
export type EstadoPrestamo = 'ACTIVO' | 'VENCIDO' | 'DEVUELTO';
export interface Prestamo {
  id: number;
  libro: Libro;
  usuario: Usuario;
  fechaPrestamo: string;
  fechaEstimada: string;
  fechaDevolucion?: string | null;
  observacion?: string | null;
  /** Calculados por el backend */
  estado: EstadoPrestamo;
  vencido: boolean;
  diasRetraso: number;
  multa?: number | null;
  multaPagada: boolean;
  multaPendiente: boolean;
  fechaPagoMulta?: string | null;
}
export type EstadoReserva = 'PENDIENTE' | 'DISPONIBLE' | 'COMPLETADA' | 'CANCELADA' | 'EXPIRADA';
export interface Reserva {
  id: number;
  libro: Libro;
  usuario: Usuario;
  fechaReserva: string;
  estado: EstadoReserva;
  /** Hasta cuándo se guarda el ejemplar apartado (estado DISPONIBLE). */
  fechaLimite?: string | null;
  /** Lugar en la cola (estado PENDIENTE). */
  posicion?: number | null;
  activa: boolean;
}
export interface Pagina<T> {
  contenido: T[];
  pagina: number;
  tamano: number;
  total: number;
  totalPaginas: number;
}
export interface Reglas {
  maxPrestamosActivos: number;
  plazoMaximoDias: number;
  multaPorDia: number;
  diasRetencionReserva: number;
  maxReservasActivas: number;
}
export interface ResumenCatalogo {
  titulos: number;
  ejemplares: number;
  disponibles: number;
  enPrestamo: number;
}
export interface Perfil {
  usuario: Usuario;
  prestamosActivos: number;
  prestamosVencidos: number;
  deudaPendiente: number;
  reservasActivas: number;
  limitePrestamos: number;
  puedePedirPrestamos: boolean;
  motivoBloqueo?: string | null;
}
export interface Reporte {
  indicadores: {
    titulos: number;
    ejemplares: number;
    ejemplaresDisponibles: number;
    lectores: number;
    prestamosActivos: number;
    prestamosVencidos: number;
    prestamosDelMes: number;
    devoluciones: number;
    reservasActivas: number;
    multasPendientes: number;
    multasCobradas: number;
  };
  masPrestados: { id: number; titulo: string; autor: string; prestamos: number }[];
  vencidos: {
    prestamoId: number;
    libro: string;
    lector: string;
    codigo: string;
    email: string;
    fechaEstimada: string;
    diasRetraso: number;
    multaEstimada: number;
  }[];
  deudores: {
    id: number;
    nombre: string;
    apellido: string;
    codigo: string;
    email: string;
    deuda: number;
    prestamosConMulta: number;
  }[];
}
