import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { Prestamo, Reporte } from '../../../modelos/modelos';
import { formatoFecha, mensajeError, soles } from '../../../servicios/utilidades';
import { PaginadorComponent } from '../../compartidos/paginador.component';

type FiltroMulta = 'MULTAS' | 'MULTAS_PAGADAS' | 'CON_MULTA';

/**
 * Multas por retraso y su cobro. La multa se calcula al devolver el préstamo (días de retraso ×
 * tarifa diaria) y queda en el propio préstamo; aquí se listan y se registra el pago.
 */
@Component({
  selector: 'app-gestion-multas',
  imports: [RouterLink, PaginadorComponent],
  templateUrl: './gestion-multas.component.html',
  styleUrl: '../../prestamos/gestion-prestamos/gestion-prestamos.component.scss',
})
export class GestionMultasComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly soles = soles;
  readonly formatoFecha = formatoFecha;
  readonly filtros: { valor: FiltroMulta; texto: string }[] = [
    { valor: 'MULTAS', texto: 'Por cobrar' },
    { valor: 'MULTAS_PAGADAS', texto: 'Pagadas' },
    { valor: 'CON_MULTA', texto: 'Todas' },
  ];

  multas: Prestamo[] = [];
  indicadores: Reporte['indicadores'] | null = null;
  estado: FiltroMulta = 'MULTAS';
  busqueda = '';
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;
  cargando = true;
  error = '';
  ok = '';

  ngOnInit(): void {
    this.cargar();
    this.cargarIndicadores();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.api
      .prestamosPagina({ q: this.busqueda, estado: this.estado, pagina: this.pagina, tamano: this.tamano })
      .subscribe({
        next: (p) => {
          this.multas = p.contenido;
          this.total = p.total;
          this.totalPaginas = p.totalPaginas;
          this.pagina = p.pagina;
          this.cargando = false;
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.error = mensajeError(e, 'No se pudieron cargar las multas.');
          this.cargando = false;
          this.cdr.markForCheck();
        },
      });
  }

  cargarIndicadores(): void {
    this.api.reporte().subscribe({
      next: (r) => {
        this.indicadores = r.indicadores;
        this.cdr.markForCheck();
      },
    });
  }

  buscar(texto: string): void {
    this.busqueda = texto;
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => {
      this.pagina = 0;
      this.cargar();
    }, 300);
  }

  filtrar(estado: FiltroMulta): void {
    if (this.estado === estado) return;
    this.estado = estado;
    this.pagina = 0;
    this.cargar();
  }

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
  }

  pagar(p: Prestamo): void {
    if (!confirm(`¿Registrar el pago de ${soles(p.multa)} de ${p.lector.nombreCompleto}?`)) return;
    this.ok = '';
    this.error = '';
    this.api.pagarMulta(p.id).subscribe({
      next: () => {
        this.ok = 'Pago de multa registrado.';
        this.cargar();
        this.cargarIndicadores();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo registrar el pago.');
        this.cdr.markForCheck();
      },
    });
  }
}
