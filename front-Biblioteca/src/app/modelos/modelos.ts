export interface Categoria {
  id: number;
  nombre: string;
  descripcion?: string;
}
export interface Libro {
  id: number;
  titulo: string;
  autor: string;
  coautores?: string[];
  editorial?: string;
  isbn?: string;
  anioPublicacion?: number;
  disponible: boolean;
  ejemplaresTotales: number;
  ejemplaresDisponibles: number;
  portadaUrl?: string | null;
  categoria?: Categoria | null;
}
export interface Usuario {
  id: number;
  nombre: string;
  apellido: string;
  codigo: string;
  email: string;
  rol: 'ADMIN' | 'LECTOR';
}
export interface Prestamo {
  id: number;
  libro: Libro;
  usuario: Usuario;
  fechaPrestamo: string;
  fechaEstimada: string;
  fechaDevolucion?: string | null;
  observacion?: string;
}
export interface Multa {
  id: number;
  prestamo: Prestamo;
  monto: number;
  fechaEmision: string;
  fechaPago?: string | null;
  estado: 'PENDIENTE' | 'PAGADA';
}
export interface Reserva {
  id: number;
  libro: Libro;
  usuario: Usuario;
  fechaSolicitud: string;
  fechaPrestamo?: string;
  prestamo?: Prestamo | null;
  estado: 'PENDIENTE' | 'ATENDIDA' | 'CANCELADA';
}
export interface ResumenBiblioteca {
  totalLibros: number;
  ejemplares: number;
  disponibles: number;
  prestamosActivos: number;
  prestamosVencidos: number;
  totalUsuarios: number;
}
export interface PrestamoActividad {
  id: number;
  titulo: string;
  usuario: string;
  email: string;
  fechaPrestamo: string;
  fechaEstimada: string;
  fechaDevolucion?: string | null;
}
