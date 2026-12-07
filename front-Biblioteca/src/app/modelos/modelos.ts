export interface Categoria {
  id: number;
  nombre: string;
  /** Jackson envía null (no omite el campo) cuando el valor no está registrado. */
  descripcion?: string | null;
}
export interface Autor {
  id: number;
  nombre: string;
  /** Solo en GET /autores. */
  cantidadLibros?: number | null;
}
export interface Libro {
  id: number;
  titulo: string;
  /** Al menos uno, ordenados por nombre. */
  autores: Autor[];
  /** "Autor 1, Autor 2" (calculado por el back-end). */
  autoresTexto: string;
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
export type EstadoLector = 'ACTIVO' | 'SUSPENDIDO';
/** Persona que se presta libros (cliente). Puede tener o no una cuenta web. */
export interface Lector {
  id: number;
  /** LEC-XXXXXXXX */
  codigo: string;
  /** 8 dígitos; null solo en lectores antiguos que aún no lo registraron. */
  dni?: string | null;
  nombres: string;
  apellidos: string;
  telefono?: string | null;
  correo?: string | null;
  estado: EstadoLector;
  suspendido: boolean;
  nombreCompleto: string;
  /** Correo de la cuenta web enlazada (solo en /lectores), o null si no tiene. */
  cuenta?: string | null;
}
/** Cuenta de acceso al sistema. */
export interface Usuario {
  id: number;
  email: string;
  rol: 'ADMIN' | 'LECTOR';
  /** Lector enlazado (cuentas LECTOR). */
  lector?: Lector | null;
}
/** Etapa guardada del préstamo. */
export type EtapaPrestamo = 'POR_RECOGER' | 'ACTIVO' | 'DEVUELTO' | 'CANCELADO' | 'EXPIRADO';
/** Estado mostrado: la etapa, o VENCIDO si está activo y pasó la fecha. */
export type EstadoPrestamo = EtapaPrestamo | 'VENCIDO';
export interface Prestamo {
  id: number;
  libro: Libro;
  lector: Lector;
  etapa: EtapaPrestamo;
  /** Fecha en que el lector lo pidió por la web. */
  fechaSolicitud?: string | null;
  /** Días de préstamo elegidos por el lector (se cuentan desde la entrega). */
  diasPrestamo?: number | null;
  /** Hasta cuándo puede recogerlo (solo POR_RECOGER). */
  fechaLimiteRecojo?: string | null;
  /** null mientras está por recoger. */
  fechaPrestamo?: string | null;
  fechaEstimada?: string | null;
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
  /** Veces que se renovó (máximo Reglas.maxRenovaciones). */
  renovaciones: number;
  /** Días para la fecha de devolución (negativo = vencido); null si no está en curso. */
  diasParaVencer?: number | null;
}
export type EstadoReserva = 'PENDIENTE' | 'DISPONIBLE' | 'COMPLETADA' | 'CANCELADA' | 'EXPIRADA';
export interface Reserva {
  id: number;
  libro: Libro;
  lector: Lector;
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
  maxRenovaciones: number;
  diasAviso: number;
  /** Días para recoger en mostrador un libro pedido por la web. */
  diasRecojo: number;
}
/** Pestaña "Por entregar": lo que un lector (o todos) tiene listo para retirar en mostrador. */
export interface PorEntregar {
  lector?: Lector | null;
  solicitudes: Prestamo[];
  reservas: Reserva[];
}
export interface ResumenCatalogo {
  titulos: number;
  ejemplares: number;
  disponibles: number;
  enPrestamo: number;
}
export interface Perfil {
  usuario: Usuario;
  /** null en cuentas de administrador. */
  lector?: Lector | null;
  prestamosActivos: number;
  prestamosVencidos: number;
  deudaPendiente: number;
  reservasActivas: number;
  /** Solicitudes web pendientes de recoger. */
  porRecoger: number;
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
/** Fila de la tabla de préstamos vencidos (GET /reportes/vencidos). */
export type PrestamoVencido = Reporte['vencidos'][number];
/** Fila de la tabla de lectores con multas (GET /reportes/deudores). */
export type LectorDeudor = Reporte['deudores'][number];
/** Filtro de estado de GET /reservas/pagina. */
export type FiltroReserva = 'ACTIVAS' | 'TODAS' | EstadoReserva;

/** Editorial con su cantidad de libros (GET /libros/editoriales). */
export interface Editorial {
  nombre: string;
  libros: number;
}
