import { inject, Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Categoria, Libro, Multa, Prestamo, PrestamoActividad, Reserva, ResumenBiblioteca, Usuario } from '../modelos/modelos';
type LibroPayload = Omit<Partial<Libro>, 'categoria'> & { categoria?: { id: number } | null };

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api';
  libros() {
    return this.http.get<Libro[]>(`${this.base}/libros`);
  }
  urlPortada(portadaUrl?: string | null): string | null {
    return portadaUrl ? `${this.base}${portadaUrl}` : null;
  }
  subirPortada(id: number, archivo: File) {
    const datos = new FormData();
    datos.append('archivo', archivo);
    return this.http.post<Libro>(`${this.base}/libros/${id}/portada`, datos);
  }
  quitarPortada(id: number) {
    return this.http.delete<Libro>(`${this.base}/libros/${id}/portada`);
  }
  guardarLibro(libro: LibroPayload, id?: number) {
    return id
      ? this.http.put<Libro>(`${this.base}/libros/${id}`, libro)
      : this.http.post<Libro>(`${this.base}/libros`, libro);
  }
  borrarLibro(id: number) {
    return this.http.delete<void>(`${this.base}/libros/${id}`);
  }
  categorias() {
    return this.http.get<Categoria[]>(`${this.base}/categorias`);
  }
  guardarCategoria(categoria: Pick<Categoria, 'nombre' | 'descripcion'>, id?: number) {
    return id
      ? this.http.put<Categoria>(`${this.base}/categorias/${id}`, categoria)
      : this.http.post<Categoria>(`${this.base}/categorias`, categoria);
  }
  borrarCategoria(id: number) {
    return this.http.delete<void>(`${this.base}/categorias/${id}`);
  }
  prestamos() {
    return this.http.get<Prestamo[]>(`${this.base}/prestamos`);
  }
  misPrestamos() {
    return this.http.get<Prestamo[]>(`${this.base}/prestamos/mios`);
  }
  usuarios() {
    return this.http.get<Usuario[]>(`${this.base}/usuarios`);
  }
  crearUsuario(usuario: Pick<Usuario, 'nombre' | 'apellido' | 'email' | 'rol'> & {clave: string}) {
    return this.http.post<Usuario>(`${this.base}/usuarios`, usuario);
  }
  borrarUsuario(id: number) {
    return this.http.delete<void>(`${this.base}/usuarios/${id}`);
  }
  crearPrestamo(data: {
    libroId: number;
    usuarioId: number;
    fechaPrestamo: string;
    observacion: string;
  }) {
    return this.http.post<Prestamo>(`${this.base}/prestamos`, data);
  }
  devolver(id: number) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}/devolver`, {});
  }
  multas() { return this.http.get<Multa[]>(`${this.base}/multas-pagos`); }
  pagarMulta(id: number) { return this.http.put<Multa>(`${this.base}/multas-pagos/${id}/pagar`, {}); }
  reservas() { return this.http.get<Reserva[]>(`${this.base}/reservas`); }
  misReservas() { return this.http.get<Reserva[]>(`${this.base}/reservas/mias`); }
  solicitarReserva(libroId: number, fechaPrestamo: string) { return this.http.post<Reserva>(`${this.base}/reservas/solicitar`, {libroId, fechaPrestamo}); }
  cambiarEstadoReserva(id: number, estado: Reserva['estado']) { return this.http.put<Reserva>(`${this.base}/reservas/${id}/estado`, {estado}); }
  resumenBiblioteca() { return this.http.get<ResumenBiblioteca>(`${this.base}/admin/reportes/resumen`); }
  actividadPrestamos() { return this.http.get<PrestamoActividad[]>(`${this.base}/admin/reportes/prestamos`); }
  autores() { return this.http.get<{nombre: string; libros: number}[]>(`${this.base}/admin/catalogo/autores`); }
  editoriales() { return this.http.get<{nombre: string; libros: number}[]>(`${this.base}/admin/catalogo/editoriales`); }
  renombrarAutor(nombre: string, nuevo: string) { return this.http.put(`${this.base}/admin/catalogo/autores/${encodeURIComponent(nombre)}`, {nombre: nuevo}); }
  renombrarEditorial(nombre: string, nuevo: string) { return this.http.put(`${this.base}/admin/catalogo/editoriales/${encodeURIComponent(nombre)}`, {nombre: nuevo}); }
  eliminarAutor(nombre: string) { return this.http.delete<void>(`${this.base}/admin/catalogo/autores/${encodeURIComponent(nombre)}`); }
  eliminarEditorial(nombre: string) { return this.http.delete<void>(`${this.base}/admin/catalogo/editoriales/${encodeURIComponent(nombre)}`); }
}
