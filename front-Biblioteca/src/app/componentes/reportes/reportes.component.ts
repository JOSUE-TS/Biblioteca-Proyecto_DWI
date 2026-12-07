import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { ApiService } from '../../servicios/api.service';
import { formatoFecha, mensajeError, soles } from '../../servicios/utilidades';
import { LectorDeudor, Pagina, PrestamoVencido, Reporte } from '../../modelos/modelos';
import { PaginadorComponent } from '../compartidos/paginador.component';

/** Estado de una tabla paginada del reporte. */
interface TablaPaginada<T> {
  q: string;
  pagina: Pagina<T> | null;
  cargando: boolean;
  temporizador?: ReturnType<typeof setTimeout>;
  pedir: (q: string, pagina: number) => void;
}

/** Panel de estadísticas de la biblioteca (solo administrador). */
@Component({
  selector: 'app-reportes',
  imports: [RouterLink, PaginadorComponent],
  template: `
    <section class="loans-page reports">
      <div class="heading">
        <div>
          <h1>Reportes</h1>
          <p>Estado de la colección, circulación, préstamos vencidos y multas.</p>
        </div>
        <button class="new" (click)="cargar()" [disabled]="cargando">{{ cargando ? 'Actualizando…' : 'Actualizar' }}</button>
      </div>
      @if (error) { <div class="error">{{ error }}</div> }

      @if (reporte; as r) {
        <div class="loan-stats kpis">
          <article><small>TÍTULOS</small><strong>{{ r.indicadores.titulos }}</strong><span>{{ r.indicadores.ejemplares }} ejemplares</span></article>
          <article><small>EJEMPLARES DISPONIBLES</small><strong>{{ r.indicadores.ejemplaresDisponibles }}</strong><span>{{ porcentajeDisponible(r) }}% de la colección</span></article>
          <article><small>LECTORES</small><strong>{{ r.indicadores.lectores }}</strong><span>registrados</span></article>
          <article><small>PRÉSTAMOS ESTE MES</small><strong>{{ r.indicadores.prestamosDelMes }}</strong><span>{{ r.indicadores.devoluciones }} {{ r.indicadores.devoluciones === 1 ? 'devolución' : 'devoluciones' }} en total</span></article>
        </div>
        <div class="loan-stats kpis">
          <article><small>PRÉSTAMOS ACTIVOS</small><strong>{{ r.indicadores.prestamosActivos }}</strong><span>en manos de lectores</span></article>
          <article><small>VENCIDOS</small><strong [class.alert-number]="r.indicadores.prestamosVencidos > 0">{{ r.indicadores.prestamosVencidos }}</strong><span>sin devolver a tiempo</span></article>
          <article><small>RESERVAS ACTIVAS</small><strong>{{ r.indicadores.reservasActivas }}</strong><span>en lista de espera</span></article>
          <article><small>MULTAS</small><strong>{{ soles(r.indicadores.multasPendientes) }}</strong><span>por cobrar · {{ soles(r.indicadores.multasCobradas) }} cobradas</span></article>
        </div>

        <div class="report-grid">
          <section class="report-card">
            <h2>Libros más prestados</h2>
            @if (r.masPrestados.length) {
              <ol class="ranking">
                @for (l of r.masPrestados; track l.id) {
                  <li>
                    <div><strong>{{ l.titulo }}</strong><small>{{ l.autor }}</small></div>
                    <div class="bar-wrap"><span class="bar" [style.width.%]="(l.prestamos / r.masPrestados[0].prestamos) * 100"></span></div>
                    <b>{{ l.prestamos }}</b>
                  </li>
                }
              </ol>
            } @else {
              <p class="empty">Todavía no hay préstamos registrados.</p>
            }
          </section>

          <section class="report-card">
            <h2>Lectores con multas pendientes</h2>
            <input class="table-search" type="search" placeholder="Buscar por lector, código, DNI o libro"
              aria-label="Buscar lectores con multas" [value]="deudores.q" (input)="buscar(deudores, $any($event.target).value)" />
            @if (deudores.pagina?.contenido?.length) {
              <table>
                <thead><tr><th>LECTOR</th><th>PRÉSTAMOS</th><th>DEUDA</th></tr></thead>
                <tbody>
                  @for (d of deudores.pagina?.contenido; track d.id) {
                    <tr>
                      <td><strong>{{ d.nombre }} {{ d.apellido }}</strong><small>{{ d.codigo }} · {{ d.email }}</small></td>
                      <td>{{ d.prestamosConMulta }}</td>
                      <td class="money">{{ soles(d.deuda) }}</td>
                    </tr>
                  }
                </tbody>
              </table>
              <app-paginador [pagina]="deudores.pagina!.pagina" [totalPaginas]="deudores.pagina!.totalPaginas"
                [total]="deudores.pagina!.total" [tamano]="tamano" etiqueta="lectores" (cambiar)="irA(deudores, $event)" />
              <a class="more" routerLink="/prestamos">Cobrar multas en Préstamos →</a>
            } @else if (deudores.cargando) {
              <p class="empty">Cargando…</p>
            } @else if (deudores.q) {
              <p class="empty">Ningún lector con multas coincide con la búsqueda.</p>
            } @else {
              <p class="empty">Ningún lector tiene multas pendientes.</p>
            }
          </section>
        </div>

        <section class="report-card wide">
          <h2>Préstamos vencidos</h2>
          <input class="table-search" type="search" placeholder="Buscar por libro, lector, código o DNI"
            aria-label="Buscar préstamos vencidos" [value]="vencidos.q" (input)="buscar(vencidos, $any($event.target).value)" />
          @if (vencidos.pagina?.contenido?.length) {
            <div class="table-scroll">
              <table>
                <thead><tr><th>LIBRO</th><th>LECTOR</th><th>DEBÍA DEVOLVERSE</th><th>RETRASO</th><th>MULTA ACUMULADA</th></tr></thead>
                <tbody>
                  @for (v of vencidos.pagina?.contenido; track v.prestamoId) {
                    <tr>
                      <td><strong>{{ v.libro }}</strong></td>
                      <td><strong>{{ v.lector }}</strong><small>{{ v.codigo }} · {{ v.email }}</small></td>
                      <td>{{ formatoFecha(v.fechaEstimada) }}</td>
                      <td><span class="status overdue">{{ v.diasRetraso }} día(s)</span></td>
                      <td class="money">{{ soles(v.multaEstimada) }}</td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
            <app-paginador [pagina]="vencidos.pagina!.pagina" [totalPaginas]="vencidos.pagina!.totalPaginas"
              [total]="vencidos.pagina!.total" [tamano]="tamano" etiqueta="préstamos vencidos" (cambiar)="irA(vencidos, $event)" />
          } @else if (vencidos.cargando) {
            <p class="empty">Cargando…</p>
          } @else if (vencidos.q) {
            <p class="empty">Ningún préstamo vencido coincide con la búsqueda.</p>
          } @else {
            <p class="empty">No hay préstamos vencidos. ¡Todo al día!</p>
          }
        </section>
      } @else if (cargando) {
        <div class="loading">Generando reporte…</div>
      }
    </section>
  `,
  styles: [`
    :host{display:block}
    .heading{display:flex;justify-content:space-between;align-items:flex-end;gap:16px}
    .heading h1{margin:10px 0 7px}
    .heading p{margin:0}
    .new{border:0;padding:12px 16px;font-size:12px;font-weight:650;cursor:pointer}
    .new:disabled{opacity:.6;cursor:default}
    .status{display:inline-block;padding:4px 7px;font-size:10px}
    .kpis{display:grid;grid-template-columns:repeat(4,1fr);margin:0 0 -1px !important}
    .kpis + .kpis{margin-bottom:28px !important}
    .kpis article{display:grid;gap:4px;background:#fbf9f2;padding:16px 18px}
    .kpis small{font-size:9px;letter-spacing:.13em;color:#71746c}
    .kpis span{font-size:11px;color:#686c66}
    .alert-number{color:#a94730 !important}
    .report-grid{display:grid;grid-template-columns:1fr 1fr;gap:18px;margin-bottom:18px}
    .report-card{background:#fbf9f2;border:1px solid #d8d1c3;padding:22px 24px}
    .report-card h2{font:500 22px 'Shippori Mincho',Georgia,serif;margin:0 0 16px;color:#242a25}
    .ranking{list-style:none;margin:0;padding:0;display:grid;gap:12px}
    .ranking li{display:grid;grid-template-columns:minmax(0,1.3fr) 1fr 28px;gap:12px;align-items:center}
    .ranking strong,.report-card td strong{display:block;font-size:12px;color:#292f29}
    .ranking small,.report-card td small{display:block;font-size:10px;color:#80857d;margin-top:3px}
    .bar-wrap{height:8px;background:#ece7da}
    .bar{display:block;height:100%;background:#a94730}
    .ranking b{font:500 16px 'Shippori Mincho',Georgia,serif;text-align:right}
    table{width:100%;border-collapse:collapse;text-align:left}
    th{font-size:8px;letter-spacing:.12em;color:#71746c;padding:8px 6px;border-bottom:1px solid #d8d1c3}
    td{font-size:11px;color:#5a6059;padding:10px 6px;border-bottom:1px solid #ebe5d8;vertical-align:top}
    .money{font-weight:600;color:#8e2f1d;white-space:nowrap}
    .table-scroll{overflow-x:auto}
    .empty{color:#686c66;font-size:12px;margin:0}
    .table-search{width:100%;margin:0 0 12px;padding:8px 10px;border:1px solid #d8d1c3;background:#fffdf7;font-size:12px}
    .more{display:inline-block;margin-top:12px;color:#a33620;font-size:11px;font-weight:600;text-decoration:none}
    .loading{padding:30px;text-align:center;color:#686c66}
    @media(max-width:900px){.report-grid{grid-template-columns:1fr}.kpis{grid-template-columns:repeat(2,1fr)}}
  `],
})
export class ReportesComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly soles = soles;
  readonly formatoFecha = formatoFecha;
  readonly tamano = 10;
  reporte: Reporte | null = null;
  /** Tablas paginadas en el servidor; los indicadores y el ranking vienen de GET /reportes. */
  readonly vencidos: TablaPaginada<PrestamoVencido> = this.tabla((q, pagina) =>
    this.api.reporteVencidos({ q, pagina, tamano: this.tamano }),
  );
  readonly deudores: TablaPaginada<LectorDeudor> = this.tabla((q, pagina) =>
    this.api.reporteDeudores({ q, pagina, tamano: this.tamano }),
  );
  cargando = true;
  error = '';

  ngOnInit(): void {
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.vencidos.temporizador);
    clearTimeout(this.deudores.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.error = '';
    this.vencidos.pedir(this.vencidos.q, this.vencidos.pagina?.pagina ?? 0);
    this.deudores.pedir(this.deudores.q, this.deudores.pagina?.pagina ?? 0);
    this.api.reporte().subscribe({
      next: (r) => {
        this.reporte = r;
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo generar el reporte.');
        this.cargando = false;
        this.cdr.markForCheck();
      },
    });
  }

  buscar<T>(tabla: TablaPaginada<T>, texto: string): void {
    tabla.q = texto;
    clearTimeout(tabla.temporizador);
    tabla.temporizador = setTimeout(() => tabla.pedir(texto, 0), 300);
  }

  irA<T>(tabla: TablaPaginada<T>, pagina: number): void {
    tabla.pedir(tabla.q, pagina);
  }

  private tabla<T>(
    consulta: (q: string, pagina: number) => Observable<Pagina<T>>,
  ): TablaPaginada<T> {
    const tabla: TablaPaginada<T> = {
      q: '',
      pagina: null,
      cargando: false,
      pedir: (q, pagina) => {
        tabla.cargando = true;
        consulta(q, pagina).subscribe({
          next: (p) => {
            tabla.pagina = p;
            tabla.cargando = false;
            this.cdr.markForCheck();
          },
          error: (e) => {
            tabla.cargando = false;
            this.error = mensajeError(e, 'No se pudo cargar una tabla del reporte.');
            this.cdr.markForCheck();
          },
        });
      },
    };
    return tabla;
  }

  porcentajeDisponible(r: Reporte): number {
    const total = r.indicadores.ejemplares;
    return total ? Math.round((r.indicadores.ejemplaresDisponibles / total) * 100) : 0;
  }
}
