import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { AuthService } from '../../../servicios/auth.service';
import { Categoria, Libro } from '../../../modelos/modelos';

@Component({
  selector: 'app-catalogo-libros',
  imports: [RouterLink],
  templateUrl: './catalogo-libros.component.html',
  styleUrl: './catalogo-libros.component.scss',
})
export class CatalogoLibrosComponent implements OnInit {
  private route = inject(ActivatedRoute);
  autorFiltro = '';
  editorialFiltro = '';
  errorReserva = '';
  private api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly auth = inject(AuthService);
  libros: Libro[] = [];
  categorias: Categoria[] = [];
  filtrados: Libro[] = [];
  busqueda = '';
  filtro = 'todos';
  categoriaFiltro = 'todas';
  cargando = true;
  error = '';
  mensaje = '';
  seleccionado: Libro | null = null;
  fechaPrestamo = this.fechaMasDias(0);
  reservaSolicitando = false;
  get disponibles(): number { return this.libros.reduce((s, l) => s + (l.ejemplaresDisponibles ?? 0), 0); }
  get ocupados(): number { return this.libros.reduce((s, l) => s + (l.ejemplaresTotales ?? 1) - (l.ejemplaresDisponibles ?? 0), 0); }
  get fechaEstimadaAutomatica(): string { return this.fechaDesdeInicioMasDias(this.fechaPrestamo, 15); }
  ngOnInit(): void {
    this.route.queryParamMap.subscribe(params => {
      this.autorFiltro = params.get('autor') || '';
      this.editorialFiltro = params.get('editorial') || '';
      this.categoriaFiltro = params.get('categoria') || 'todas';
      this.filtrar();
    });
    this.cargar();
    this.api.categorias().subscribe({
      next: (categorias) => {
        this.categorias = categorias;
        this.cdr.markForCheck();
      },
    });
  }
  cargar(): void {
    this.cargando = true;
    this.api.libros().subscribe({
      next: (d) => {
        this.libros = d;
        this.filtrar();
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: () => {
        this.error = 'No se pudo cargar el catálogo. Verifica que el servidor esté activo.';
        this.cargando = false;
        this.cdr.markForCheck();
      },
    });
  }
  filtrar(): void {
    const q = this.busqueda.trim().toLocaleLowerCase();
    this.filtrados = this.libros.filter(
      (l) =>
        (!this.autorFiltro || [l.autor, ...(l.coautores ?? [])].some(n => n.toLocaleLowerCase() === this.autorFiltro.toLocaleLowerCase())) &&
        (!this.editorialFiltro || l.editorial?.toLocaleLowerCase() === this.editorialFiltro.toLocaleLowerCase()) &&
        (this.filtro === 'todos' ||
          (this.filtro === 'disponibles' ? l.ejemplaresDisponibles > 0 : l.ejemplaresDisponibles < 1)) &&
        (this.categoriaFiltro === 'todas' ||
          String(l.categoria?.id ?? '') === this.categoriaFiltro) &&
        (!q ||
          `${l.titulo} ${[l.autor, ...(l.coautores ?? [])].join(' ')} ${l.categoria?.nombre ?? ''}`.toLocaleLowerCase().includes(q)),
    );
  }
  borrar(libro: Libro): void {
    if (!confirm(`¿Eliminar “${libro.titulo}”?`)) return;
    this.api.borrarLibro(libro.id).subscribe({
      next: () => {
        this.mensaje = 'Libro eliminado.';
        this.cdr.markForCheck();
        this.cargar();
      },
      error: (e) => {
        this.error = e.error?.detail || 'No se pudo eliminar. Puede tener préstamos, reservas o una categoría asociada.';
        this.cdr.markForCheck();
      },
    });
  }
  iniciales(titulo: string): string {
    return titulo
      .split(' ')
      .slice(0, 2)
      .map((s) => s[0])
      .join('')
      .toUpperCase();
  }

  urlPortada(portadaUrl?: string | null): string | null {
    return this.api.urlPortada(portadaUrl);
  }

  fechaMasDias(dias: number): string {
    const fecha = new Date();
    fecha.setDate(fecha.getDate() + dias);
    fecha.setMinutes(fecha.getMinutes() - fecha.getTimezoneOffset());
    return fecha.toISOString().slice(0, 10);
  }

  private fechaDesdeInicioMasDias(fecha: string, dias: number): string {
    const [year, month, day] = fecha.split('-').map(Number);
    if (!year || !month || !day) return '';
    return new Date(Date.UTC(year, month - 1, day + dias)).toISOString().slice(0, 10);
  }

  solicitarReserva(): void {
    if (!this.seleccionado || this.reservaSolicitando) return;
    if (!this.fechaPrestamo) { this.errorReserva = 'Selecciona la fecha en que deseas el préstamo.'; return; }
    this.errorReserva = '';
    if (!window.confirm(`¿Enviar solicitud de reserva para “${this.seleccionado.titulo}” con fecha de préstamo ${this.fechaPrestamo}? El administrador debe aceptarla; la devolución será el ${this.fechaEstimadaAutomatica}.`)) return;
    this.reservaSolicitando = true;
    this.api.solicitarReserva(this.seleccionado.id, this.fechaPrestamo).subscribe({
      next: () => { this.mensaje = `Solicitud de reserva de “${this.seleccionado?.titulo}” enviada al administrador.`; this.seleccionado = null; this.reservaSolicitando = false; this.cdr.markForCheck(); },
      error: (e) => { this.errorReserva = e.error?.detail || (e.status === 0 ? 'No hay conexión con la biblioteca. Vuelve a intentarlo.' : 'No se pudo enviar la solicitud. Vuelve a intentarlo.'); this.reservaSolicitando = false; this.cdr.markForCheck(); },
    });
  }
}
