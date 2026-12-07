import { inject, Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import {
  Autor,
  Categoria,
  Editorial,
  EstadoLector,
  FiltroReserva,
  LectorDeudor,
  Lector,
  Libro,
  Pagina,
  Perfil,
  PorEntregar,
  Prestamo,
  PrestamoVencido,
  Reglas,
  Reporte,
  Reserva,
  ResumenCatalogo,
  Usuario,
} from '../modelos/modelos';
import { environment } from '../../environments/environment';
type LibroPayload = Omit<Partial<Libro>, 'categoria' | 'autores' | 'autoresTexto'> & {
  categoria?: { id: number } | null;
  autores: { id: number }[];
};
/** Datos de una cuenta: el DNI enlaza las cuentas LECTOR con su lector. */
export interface DatosCuenta {
  email: string;
  clave?: string;
  rol: 'ADMIN' | 'LECTOR';
  dniLector?: string | null;
}
/** Parámetros comunes de los listados paginados. */
export interface FiltroPagina {
  q?: string;
  pagina?: number;
  tamano?: number;
}
function paramsPagina(filtro: FiltroPagina): HttpParams {
  return new HttpParams()
    .set('q', filtro.q ?? '')
    .set('pagina', filtro.pagina ?? 0)
    .set('tamano', filtro.tamano ?? 10);
}
export type DatosLector = Pick<Lector, 'nombres' | 'apellidos' | 'dni' | 'telefono' | 'correo'>;

@Injectable({ providedIn: 'root' })
export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly base = environment.apiUrl;

  // ---- Libros ----
  libros() {
    return this.http.get<Libro[]>(`${this.base}/libros`);
  }
  libro(id: number) {
    return this.http.get<Libro>(`${this.base}/libros/${id}`);
  }
  librosPagina(filtro: {
    q?: string;
    categoriaId?: number | null;
    estado?: string;
    autorId?: number | null;
    editorial?: string;
    pagina?: number;
    tamano?: number;
  }) {
    let params = new HttpParams()
      .set('q', filtro.q ?? '')
      .set('estado', filtro.estado ?? 'todos')
      .set('pagina', filtro.pagina ?? 0)
      .set('tamano', filtro.tamano ?? 12);
    if (filtro.categoriaId != null) params = params.set('categoriaId', filtro.categoriaId);
    if (filtro.autorId != null) params = params.set('autorId', filtro.autorId);
    if (filtro.editorial) params = params.set('editorial', filtro.editorial);
    return this.http.get<Pagina<Libro>>(`${this.base}/libros/pagina`, { params });
  }
  /** Editoriales registradas en los libros, con su cantidad de libros. */
  editoriales() {
    return this.http.get<Editorial[]>(`${this.base}/libros/editoriales`);
  }
  /** Renombra una editorial en todos sus libros (solo administrador). */
  renombrarEditorial(actual: string, nuevo: string) {
    return this.http.put<{ librosActualizados: number }>(`${this.base}/libros/editoriales`, { actual, nuevo });
  }
  resumenCatalogo() {
    return this.http.get<ResumenCatalogo>(`${this.base}/libros/resumen`);
  }
  /**
   * URL de la imagen de portada (GET /libros/{id}/portada?v=..., pública para usarla en <img>),
   * o null si el libro no tiene. El parámetro v cambia al reemplazar la portada, así el navegador
   * no muestra la versión anterior guardada en caché.
   */
  urlPortada(libro?: Pick<Libro, 'tienePortada' | 'portadaUrl'> | null): string | null {
    const url = libro?.tienePortada ? libro.portadaUrl : null;
    // Las URLs antiguas (/uploads/portadas/...) que aún no se migraron no se muestran.
    return url?.startsWith('/libros/') ? `${this.base}${url}` : null;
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

  // ---- Categorías ----
  categorias() {
    return this.http.get<Categoria[]>(`${this.base}/categorias`);
  }
  /** Listado paginado con búsqueda por nombre (GET /categorias sigue sin paginar para los selectores). */
  categoriasPagina(filtro: FiltroPagina) {
    return this.http.get<Pagina<Categoria>>(`${this.base}/categorias/pagina`, { params: paramsPagina(filtro) });
  }
  guardarCategoria(categoria: Pick<Categoria, 'nombre' | 'descripcion'>, id?: number) {
    return id
      ? this.http.put<Categoria>(`${this.base}/categorias/${id}`, categoria)
      : this.http.post<Categoria>(`${this.base}/categorias`, categoria);
  }
  borrarCategoria(id: number) {
    return this.http.delete<void>(`${this.base}/categorias/${id}`);
  }

  // ---- Autores ----
  autores(q = '') {
    return this.http.get<Autor[]>(`${this.base}/autores`, { params: new HttpParams().set('q', q) });
  }
  /** Listado paginado con búsqueda por nombre (GET /autores sigue sin paginar para el formulario de libro). */
  autoresPagina(filtro: FiltroPagina) {
    return this.http.get<Pagina<Autor>>(`${this.base}/autores/pagina`, { params: paramsPagina(filtro) });
  }
  guardarAutor(autor: Pick<Autor, 'nombre'>, id?: number) {
    return id
      ? this.http.put<Autor>(`${this.base}/autores/${id}`, autor)
      : this.http.post<Autor>(`${this.base}/autores`, autor);
  }
  borrarAutor(id: number) {
    return this.http.delete<void>(`${this.base}/autores/${id}`);
  }

  // ---- Lectores ----
  lectoresPagina(filtro: { q?: string; estado?: string; pagina?: number; tamano?: number }) {
    const params = new HttpParams()
      .set('q', filtro.q ?? '')
      .set('estado', filtro.estado ?? 'TODOS')
      .set('pagina', filtro.pagina ?? 0)
      .set('tamano', filtro.tamano ?? 10);
    return this.http.get<Pagina<Lector>>(`${this.base}/lectores/pagina`, { params });
  }
  lectorPorDni(dni: string) {
    return this.http.get<Lector>(`${this.base}/lectores/dni/${encodeURIComponent(dni)}`);
  }
  guardarLector(lector: DatosLector, id?: number) {
    return id
      ? this.http.put<Lector>(`${this.base}/lectores/${id}`, lector)
      : this.http.post<Lector>(`${this.base}/lectores`, lector);
  }
  cambiarEstadoLector(id: number, estado: EstadoLector) {
    const accion = estado === 'SUSPENDIDO' ? 'suspender' : 'activar';
    return this.http.put<Lector>(`${this.base}/lectores/${id}/${accion}`, {});
  }

  // ---- Préstamos ----
  reglas() {
    return this.http.get<Reglas>(`${this.base}/prestamos/reglas`);
  }
  prestamos() {
    return this.http.get<Prestamo[]>(`${this.base}/prestamos`);
  }
  /** Listado paginado; lectorId, anio y mes son opcionales (historial de un lector, filtro por fecha). */
  prestamosPagina(filtro: {
    q?: string;
    estado?: string;
    lectorId?: number | null;
    anio?: number | null;
    mes?: number | null;
    pagina?: number;
    tamano?: number;
  }) {
    let params = new HttpParams()
      .set('q', filtro.q ?? '')
      .set('estado', filtro.estado ?? 'TODOS')
      .set('pagina', filtro.pagina ?? 0)
      .set('tamano', filtro.tamano ?? 10);
    if (filtro.lectorId != null) params = params.set('lectorId', filtro.lectorId);
    if (filtro.anio != null) {
      params = params.set('anio', filtro.anio);
      if (filtro.mes != null) params = params.set('mes', filtro.mes);
    }
    return this.http.get<Pagina<Prestamo>>(`${this.base}/prestamos/pagina`, { params });
  }
  misPrestamos() {
    return this.http.get<Prestamo[]>(`${this.base}/prestamos/mios`);
  }
  /** Historial paginado del lector: devueltos, cancelados y expirados. */
  miHistorial(filtro: FiltroPagina) {
    return this.http.get<Pagina<Prestamo>>(`${this.base}/prestamos/mios/historial`, {
      params: paramsPagina(filtro),
    });
  }
  /** Pedido web: queda POR_RECOGER; el plazo de días empieza al recogerlo en mostrador. */
  solicitarPrestamo(data: { libroId: number; diasPrestamo: number; observacion?: string }) {
    return this.http.post<Prestamo>(`${this.base}/prestamos/solicitar`, data);
  }
  /** Anula una solicitud por recoger (el lector, las suyas; el administrador, cualquiera). */
  cancelarSolicitud(id: number) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}/cancelar`, {});
  }
  porEntregar(dni = '') {
    return this.http.get<PorEntregar>(`${this.base}/prestamos/por-entregar`, {
      params: new HttpParams().set('dni', dni),
    });
  }
  entregarSolicitud(id: number) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}/entregar`, {});
  }
  entregarReserva(id: number, data: { diasPrestamo: number; observacion?: string }) {
    return this.http.put<Prestamo>(`${this.base}/reservas/${id}/entregar`, data);
  }
  /** Préstamo en mostrador: el libro se entrega en el momento. */
  crearPrestamo(data: {
    libroId: number;
    lectorId: number;
    fechaEstimada: string;
    observacion: string;
  }) {
    return this.http.post<Prestamo>(`${this.base}/prestamos`, data);
  }
  actualizarPrestamo(id: number, data: { fechaEstimada?: string | null; observacion?: string }) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}`, data);
  }
  /** Renueva un préstamo. Sin fecha, el back-end aplica el plazo máximo contado desde hoy. */
  renovarPrestamo(id: number, fechaEstimada?: string) {
    return this.http.put<Prestamo>(
      `${this.base}/prestamos/${id}/renovar`,
      fechaEstimada ? { fechaEstimada } : {},
    );
  }
  devolver(id: number) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}/devolver`, {});
  }
  pagarMulta(id: number) {
    return this.http.put<Prestamo>(`${this.base}/prestamos/${id}/pagar-multa`, {});
  }
  borrarPrestamo(id: number) {
    return this.http.delete<void>(`${this.base}/prestamos/${id}`);
  }

  // ---- Reservas ----
  reservas() {
    return this.http.get<Reserva[]>(`${this.base}/reservas`);
  }
  /** Listado paginado del administrador, con búsqueda por libro, lector o DNI. */
  reservasPagina(filtro: FiltroPagina & { estado?: FiltroReserva }) {
    return this.http.get<Pagina<Reserva>>(`${this.base}/reservas/pagina`, {
      params: paramsPagina(filtro).set('estado', filtro.estado ?? 'ACTIVAS'),
    });
  }
  misReservas() {
    return this.http.get<Reserva[]>(`${this.base}/reservas/mias`);
  }
  reservar(libroId: number) {
    return this.http.post<Reserva>(`${this.base}/reservas`, { libroId });
  }
  cancelarReserva(id: number) {
    return this.http.put<Reserva>(`${this.base}/reservas/${id}/cancelar`, {});
  }

  // ---- Usuarios ----
  usuarios() {
    return this.http.get<Usuario[]>(`${this.base}/usuarios`);
  }
  usuariosPagina(filtro: { q?: string; pagina?: number; tamano?: number }) {
    const params = new HttpParams()
      .set('q', filtro.q ?? '')
      .set('pagina', filtro.pagina ?? 0)
      .set('tamano', filtro.tamano ?? 10);
    return this.http.get<Pagina<Usuario>>(`${this.base}/usuarios/pagina`, { params });
  }
  guardarUsuario(usuario: DatosCuenta, id?: number) {
    return id
      ? this.http.put<Usuario>(`${this.base}/usuarios/${id}`, usuario)
      : this.http.post<Usuario>(`${this.base}/usuarios`, usuario);
  }
  borrarUsuario(id: number) {
    return this.http.delete<void>(`${this.base}/usuarios/${id}`);
  }

  // ---- Perfil y reportes ----
  perfil() {
    return this.http.get<Perfil>(`${this.base}/perfil`);
  }
  actualizarPerfil(datos: { nombres: string; apellidos: string; telefono?: string; dni?: string }) {
    return this.http.put<Lector>(`${this.base}/perfil`, datos);
  }
  cambiarClave(datos: { claveActual: string; claveNueva: string }) {
    return this.http.put<{ mensaje: string }>(`${this.base}/perfil/clave`, datos);
  }
  reporte() {
    return this.http.get<Reporte>(`${this.base}/reportes`);
  }
  reporteVencidos(filtro: FiltroPagina) {
    return this.http.get<Pagina<PrestamoVencido>>(`${this.base}/reportes/vencidos`, {
      params: paramsPagina(filtro),
    });
  }
  reporteDeudores(filtro: FiltroPagina) {
    return this.http.get<Pagina<LectorDeudor>>(`${this.base}/reportes/deudores`, {
      params: paramsPagina(filtro),
    });
  }
}
