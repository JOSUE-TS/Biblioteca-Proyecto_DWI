import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { ApiService } from '../../../servicios/api.service';
import { AuthService } from '../../../servicios/auth.service';
import { formatoFecha, mensajeError } from '../../../servicios/utilidades';
import { Categoria, Libro, Reglas, ResumenCatalogo } from '../../../modelos/modelos';
import { PaginadorComponent } from '../../compartidos/paginador.component';

@Component({
  selector: 'app-catalogo-libros',
  imports: [RouterLink, PaginadorComponent],
  templateUrl: './catalogo-libros.component.html',
  styleUrl: './catalogo-libros.component.scss',
})
export class CatalogoLibrosComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly auth = inject(AuthService);
  private readonly ruta = inject(ActivatedRoute);
  private suscripcionRuta?: Subscription;

  /** Libros de la página actual (el filtrado y la paginación se hacen en el servidor). */
  filtrados: Libro[] = [];
  categorias: Categoria[] = [];
  resumen: ResumenCatalogo | null = null;
  reglas: Reglas | null = null;
  busqueda = '';
  filtro = 'todos';
  categoriaFiltro = 'todas';
  /** Filtros que llegan por la URL (?autorId=..&autor=.. o ?editorial=..): "libros de un autor / editorial". */
  autorId: number | null = null;
  autorNombre = '';
  editorialFiltro = '';
  pagina = 0;
  readonly tamano = 12;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;

  cargando = true;
  error = '';
  mensaje = '';
  seleccionado: Libro | null = null;
  /** Días de préstamo que elige el lector; se cuentan desde que lo recoge en mostrador. */
  plazoMaximo = 14;
  diasPrestamo = 14;
  solicitando = false;

  get disponibles(): number {
    return this.resumen?.disponibles ?? 0;
  }
  get ocupados(): number {
    return this.resumen?.enPrestamo ?? 0;
  }
  get titulos(): number {
    return this.resumen?.titulos ?? 0;
  }

  /** Texto del aviso "Libros de ...", o '' si no hay filtro de autor ni de editorial. */
  get filtroOrigen(): string {
    if (this.autorId != null) return this.autorNombre || 'este autor';
    return this.editorialFiltro;
  }

  ngOnInit(): void {
    // Cada cambio de ?autorId / ?editorial vuelve a la primera página con ese filtro.
    this.suscripcionRuta = this.ruta.queryParamMap.subscribe((params) => {
      const id = Number(params.get('autorId'));
      this.autorId = Number.isInteger(id) && id > 0 ? id : null;
      this.autorNombre = this.autorId != null ? (params.get('autor') ?? '') : '';
      this.editorialFiltro = this.autorId == null ? (params.get('editorial') ?? '').trim() : '';
      this.seleccionado = null;
      this.pagina = 0;
      this.cargar();
    });
    this.api.categorias().subscribe({
      next: (categorias) => {
        this.categorias = categorias;
        this.cdr.markForCheck();
      },
    });
    this.api.reglas().subscribe({
      next: (r) => {
        this.reglas = r;
        this.plazoMaximo = r.plazoMaximoDias;
        this.diasPrestamo = r.plazoMaximoDias;
        this.cdr.markForCheck();
      },
    });
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
    this.suscripcionRuta?.unsubscribe();
  }

  cargar(): void {
    this.cargando = true;
    this.api
      .librosPagina({
        q: this.busqueda,
        estado: this.filtro,
        categoriaId: this.categoriaFiltro === 'todas' ? null : Number(this.categoriaFiltro),
        autorId: this.autorId,
        editorial: this.editorialFiltro,
        pagina: this.pagina,
        tamano: this.tamano,
      })
      .subscribe({
        next: (p) => {
          this.filtrados = p.contenido;
          this.total = p.total;
          this.totalPaginas = p.totalPaginas;
          this.pagina = p.pagina;
          this.cargando = false;
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.error = mensajeError(e, 'No se pudo cargar el catálogo. Verifica que el servidor esté activo.');
          this.cargando = false;
          this.cdr.markForCheck();
        },
      });
    this.api.resumenCatalogo().subscribe({
      next: (r) => {
        this.resumen = r;
        this.cdr.markForCheck();
      },
    });
  }

  /** Búsqueda con espera corta para no consultar al servidor en cada tecla. */
  buscar(texto: string): void {
    this.busqueda = texto;
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => this.filtrar(), 300);
  }

  filtrar(): void {
    this.pagina = 0;
    this.cargar();
  }

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
    if (typeof window !== 'undefined') window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  borrar(libro: Libro): void {
    if (!confirm(`¿Eliminar “${libro.titulo}”?`)) return;
    this.error = '';
    this.mensaje = '';
    this.api.borrarLibro(libro.id).subscribe({
      next: () => {
        this.mensaje = 'Libro eliminado.';
        if (this.filtrados.length === 1 && this.pagina > 0) this.pagina--;
        this.cargar();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo eliminar el libro.');
        this.cdr.markForCheck();
      },
    });
  }

  abrir(libro: Libro): void {
    this.error = '';
    this.mensaje = '';
    this.diasPrestamo = this.plazoMaximo;
    this.seleccionado = libro;
  }

  iniciales(titulo: string): string {
    return titulo
      .split(' ')
      .slice(0, 2)
      .map((s) => s[0])
      .join('')
      .toUpperCase();
  }

  urlPortada(libro: Libro): string | null {
    return this.api.urlPortada(libro);
  }

  solicitarPrestamo(): void {
    if (!this.seleccionado || !this.seleccionado.disponible || this.solicitando) return;
    const dias = Number(this.diasPrestamo);
    if (!Number.isInteger(dias) || dias < 1 || dias > this.plazoMaximo) {
      this.error = `Elige entre 1 y ${this.plazoMaximo} días de préstamo.`;
      return;
    }
    this.solicitando = true;
    this.error = '';
    const titulo = this.seleccionado.titulo;
    this.api.solicitarPrestamo({ libroId: this.seleccionado.id, diasPrestamo: dias }).subscribe({
      next: (p) => {
        this.mensaje =
          `Te apartamos un ejemplar de “${titulo}”. Recógelo en el mostrador con tu DNI hasta el ` +
          `${formatoFecha(p.fechaLimiteRecojo)}; el plazo de ${dias} ${dias === 1 ? 'día' : 'días'} ` +
          'empieza cuando lo recojas. Puedes cancelarlo en «Mis préstamos».';
        this.seleccionado = null;
        this.solicitando = false;
        this.cargar();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo solicitar el préstamo.');
        this.solicitando = false;
        this.cdr.markForCheck();
      },
    });
  }

  reservar(): void {
    if (!this.seleccionado || this.solicitando) return;
    this.solicitando = true;
    this.error = '';
    const titulo = this.seleccionado.titulo;
    this.api.reservar(this.seleccionado.id).subscribe({
      next: (r) => {
        this.mensaje = `Reservaste “${titulo}”. Estás en el puesto ${r.posicion ?? 1} de la lista de espera; te apartaremos un ejemplar cuando se devuelva.`;
        this.seleccionado = null;
        this.solicitando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo registrar la reserva.');
        this.solicitando = false;
        this.cdr.markForCheck();
      },
    });
  }
}
