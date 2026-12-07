import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { formatoFecha, mensajeError, porVencer, soles, textoVence } from '../../../servicios/utilidades';
import { Perfil, Prestamo, Reglas, Reserva } from '../../../modelos/modelos';
import { PaginadorComponent } from '../../compartidos/paginador.component';

@Component({
  selector: 'app-mis-prestamos',
  template: `
    <section class="page">
      <header>
        <div>
          <span class="eyebrow">MI ACTIVIDAD</span>
          <h1>Mis préstamos</h1>
          <p>Consulta los libros que tienes, cuándo debes devolverlos y tus reservas.</p>
        </div>
        <a routerLink="/catalogo">Explorar catálogo →</a>
      </header>

      @if (perfil) {
        @if (!perfil.puedePedirPrestamos && perfil.motivoBloqueo) {
          <p class="account-alert">{{ perfil.motivoBloqueo }}</p>
        } @else {
          <p class="account-alert ok-note">{{ cupoDisponible(perfil) }}</p>
        }
      }
      @if (error) { <p class="error">{{ error }}</p> }
      @if (mensaje) { <p class="success">{{ mensaje }}</p> }

      @if (reservas.length) {
        <h2 class="section-title">Mis reservas</h2>
        <div class="loans">
          @for (r of reservas; track r.id) {
            <article [class.inactive]="!r.activa">
              <div class="book">
                <span class="state" [class.ready]="r.estado === 'DISPONIBLE'" [class.returned]="!r.activa">{{ estadoReserva(r) }}</span>
                <h2>{{ r.libro.titulo }}</h2>
                <p>{{ r.libro.autoresTexto }}</p>
              </div>
              <dl>
                <div><dt>Reservado</dt><dd>{{ r.fechaReserva.slice(0, 10) }}</dd></div>
                @if (r.estado === 'DISPONIBLE') {
                  <div><dt>Recógelo en mostrador hasta</dt><dd>{{ formatoFecha(r.fechaLimite) }}</dd></div>
                }
                @if (r.activa) {
                  <div><dt></dt><dd><button class="link" (click)="cancelar(r)">Cancelar reserva</button></dd></div>
                }
              </dl>
            </article>
          }
        </div>
      }

      @if (porRecoger.length) {
        <h2 class="section-title">Por recoger en mostrador</h2>
        <p class="hint">Acércate al mostrador con tu DNI. El plazo de devolución empieza el día que lo recoges.</p>
        <div class="loans">
          @for (p of porRecoger; track p.id) {
            <article class="pickup">
              <div class="book">
                <span class="state ready">POR RECOGER</span>
                <h2>{{ p.libro.titulo }}</h2>
                <p>{{ p.libro.autoresTexto }}</p>
              </div>
              <dl>
                <div><dt>Solicitado</dt><dd>{{ formatoFecha(p.fechaSolicitud) }}</dd></div>
                <div><dt>Recógelo hasta</dt><dd>{{ formatoFecha(p.fechaLimiteRecojo) }}</dd></div>
                <div><dt>Días de préstamo</dt><dd>{{ p.diasPrestamo }}</dd></div>
                <div><dt></dt><dd><button class="link" [disabled]="cancelando === p.id" (click)="cancelarSolicitud(p)">
                  {{ cancelando === p.id ? 'Cancelando…' : 'Cancelar solicitud' }}</button></dd></div>
              </dl>
            </article>
          }
        </div>
      }

      <h2 class="section-title">Préstamos en curso</h2>
      @if (cargando) {
        <p class="empty">Cargando tus préstamos…</p>
      } @else if (!prestamos.length) {
        <div class="empty">
          <h2>Aún no tienes préstamos</h2>
          <p>Abre la ficha de un libro disponible en el catálogo para solicitarlo y recógelo en mostrador.</p>
        </div>
      } @else {
        @if (!enCurso.length) {
          <p class="empty small">No tienes libros pendientes de devolver.</p>
        }
        <div class="loans">
          @for (p of enCurso; track p.id) {
            <article [class.late]="p.vencido" [class.soon]="esPorVencer(p)">
              <div class="book">
                <span class="state" [class.overdue]="p.vencido" [class.soon]="esPorVencer(p)">{{ estadoPrestamo(p) }}</span>
                <h2>{{ p.libro.titulo }}</h2>
                <p>{{ p.libro.autoresTexto }}</p>
                @if (esPorVencer(p)) {
                  <p class="aviso">{{ textoVence(p.diasParaVencer) }}: devuélvelo o renuévalo a tiempo.</p>
                }
              </div>
              <dl>
                <div><dt>Retirado</dt><dd>{{ formatoFecha(p.fechaPrestamo) }}</dd></div>
                <div><dt>Devolver antes de</dt><dd>{{ formatoFecha(p.fechaEstimada) }}</dd></div>
                <div><dt>Renovaciones</dt><dd>{{ p.renovaciones || 0 }}@if (reglas) { de {{ reglas.maxRenovaciones }} }</dd></div>
                @if (p.vencido && reglas) {
                  <div><dt>Multa acumulada</dt><dd class="debt">{{ soles(p.diasRetraso * reglas.multaPorDia) }}</dd></div>
                }
                @if (puedeRenovar(p)) {
                  <div><dt></dt><dd><button class="link" [disabled]="renovando === p.id" (click)="renovar(p)">
                    {{ renovando === p.id ? 'Renovando…' : 'Renovar' }}</button></dd></div>
                }
              </dl>
            </article>
          }
        </div>

        <h2 class="section-title">Historial</h2>
        @if (!historial.length) {
          <p class="empty small">{{ cargandoHistorial ? 'Cargando historial…' : 'Todavía no tienes préstamos terminados.' }}</p>
        } @else {
          <div class="loans">
            @for (p of historial; track p.id) {
              <article class="inactive-soft">
                <div class="book">
                  <span class="state returned">{{ estadoPrestamo(p) }}</span>
                  <h2>{{ p.libro.titulo }}</h2>
                  <p>{{ p.libro.autoresTexto }}</p>
                </div>
                @if (p.etapa !== 'DEVUELTO') {
                  <dl>
                    <div><dt>Solicitado</dt><dd>{{ formatoFecha(p.fechaSolicitud) }}</dd></div>
                    <div><dt>{{ p.etapa === 'EXPIRADO' ? 'No se recogió' : 'Cancelado' }}</dt><dd>Sin multa</dd></div>
                  </dl>
                } @else {
                <dl>
                  <div><dt>Retirado</dt><dd>{{ formatoFecha(p.fechaPrestamo) }}</dd></div>
                  <div><dt>Devuelto el</dt><dd>{{ formatoFecha(p.fechaDevolucion) }}</dd></div>
                  <div>
                    <dt>Multa</dt>
                    @if (p.multa) {
                      <dd [class.debt]="p.multaPendiente" [class.paid]="p.multaPagada">
                        {{ soles(p.multa) }} · {{ p.multaPagada ? 'Pagada' + (p.fechaPagoMulta ? ' el ' + p.fechaPagoMulta : '') : 'Pendiente' }}
                      </dd>
                    } @else {
                      <dd class="paid">Sin multa</dd>
                    }
                  </div>
                </dl>
                }
              </article>
            }
          </div>
          <app-paginador
            [pagina]="paginaHistorial"
            [totalPaginas]="totalPaginasHistorial"
            [total]="totalHistorial"
            [tamano]="tamanoHistorial"
            etiqueta="préstamos terminados"
            (cambiar)="irAPaginaHistorial($event)"
          />
        }
      }
    </section>
  `,
  styles: [`
    :host{display:block}.page{max-width:1100px;margin:auto;padding:clamp(30px,5vw,64px)}header{display:flex;justify-content:space-between;align-items:end;border-bottom:1px solid #bdb5a5;padding-bottom:25px;margin-bottom:28px}.eyebrow{font:600 13px 'DM Sans',sans-serif;letter-spacing:.16em;color:#a94730}h1{font:500 clamp(36px,5vw,56px)/1.1 'Shippori Mincho',Georgia,serif;margin:9px 0;color:#202723;letter-spacing:-.04em}header p,.book p{color:#686c66;font:16px 'DM Sans',sans-serif;margin:0}a{color:#a33620;text-decoration:none;font:600 15px 'DM Sans',sans-serif}.loans{display:grid;gap:12px}article{display:flex;justify-content:space-between;align-items:center;gap:24px;padding:23px 25px;background:#fff;border:1px solid #ded8ca}article.late{border-left:3px solid #a94730}article.inactive{opacity:.65}.state{font:600 12px 'DM Sans',sans-serif;letter-spacing:.1em;color:#4d6848}.state.returned{color:#777}.state.overdue{color:#a94730}.state.ready{color:#2f5168}h2{font:500 22px 'Shippori Mincho',Georgia,serif;color:#202723;margin:8px 0 4px}.section-title{font-size:26px;margin:30px 0 14px}dl{display:flex;gap:32px;margin:0}dl div{min-width:120px}dt{font:13px 'DM Sans',sans-serif;color:#777}dd{font:15px 'DM Sans',sans-serif;color:#202723;margin:6px 0 0}dd.debt{color:#a94730;font-weight:600}.link{border:0;background:none;padding:0;color:#a33620;font:600 13px 'DM Sans',sans-serif;cursor:pointer}.empty{padding:52px 20px;text-align:center;background:#fff;border:1px dashed #d8d1c3;color:#686c66}.empty h2{margin-top:0}.empty.small{padding:20px}.hint{color:#686c66;font:15px 'DM Sans',sans-serif;margin:-6px 0 14px}article.pickup{border-left:3px solid #2f5168;background:#f4f8fb}article.soon{border-left:3px solid #c08a1e;background:#fffaf0}.state.soon{color:#9a6b0c}.aviso{margin-top:8px!important;color:#9a6b0c!important;font-weight:600!important;font-size:14px!important}dd.paid{color:#4d6848}.link[disabled]{opacity:.6;cursor:default}.error{background:#f6e7e2;padding:12px;color:#873d2c}.success{background:#e8eee3;padding:12px;color:#38543d}@media(max-width:650px){header,article{align-items:flex-start;flex-direction:column}dl{flex-wrap:wrap;gap:16px}}
  `],
  imports: [RouterLink, PaginadorComponent],
})
export class MisPrestamosComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly soles = soles;
  readonly textoVence = textoVence;
  readonly formatoFecha = formatoFecha;
  prestamos: Prestamo[] = [];
  /** Por recoger y en curso salen de /prestamos/mios; el historial se pide paginado. */
  porRecoger: Prestamo[] = [];
  enCurso: Prestamo[] = [];
  /** Página actual del historial (devueltos, cancelados o expirados). */
  paginaHistorial = 0;
  readonly tamanoHistorial = 10;
  totalHistorial = 0;
  totalPaginasHistorial = 0;
  cargandoHistorial = false;
  cancelando: number | null = null;
  historial: Prestamo[] = [];
  renovando: number | null = null;
  reservas: Reserva[] = [];
  perfil: Perfil | null = null;
  reglas: Reglas | null = null;
  cargando = true;
  error = '';
  mensaje = '';

  ngOnInit(): void {
    this.cargar();
    this.api.reglas().subscribe({ next: (r) => { this.reglas = r; this.cdr.markForCheck(); } });
  }

  cargar(): void {
    this.api.misPrestamos().subscribe({
      next: (data) => {
        this.prestamos = data;
        this.porRecoger = data.filter((p) => p.etapa === 'POR_RECOGER');
        this.enCurso = data.filter((p) => p.etapa === 'ACTIVO');
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => { this.error = mensajeError(e, 'No se pudieron cargar tus préstamos.'); this.cargando = false; this.cdr.markForCheck(); },
    });
    this.cargarHistorial();
    this.api.misReservas().subscribe({
      // Solo se muestran las activas y las cerradas en los últimos días para no llenar la pantalla.
      next: (data) => { this.reservas = data.filter((r) => r.activa).concat(data.filter((r) => !r.activa).slice(0, 3)); this.cdr.markForCheck(); },
    });
    this.api.perfil().subscribe({ next: (p) => { this.perfil = p; this.cdr.markForCheck(); } });
  }

  cargarHistorial(): void {
    this.cargandoHistorial = true;
    this.api.miHistorial({ pagina: this.paginaHistorial, tamano: this.tamanoHistorial }).subscribe({
      next: (p) => {
        this.historial = p.contenido;
        this.totalHistorial = p.total;
        this.totalPaginasHistorial = p.totalPaginas;
        this.paginaHistorial = p.pagina;
        this.cargandoHistorial = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.cargandoHistorial = false;
        this.error = mensajeError(e, 'No se pudo cargar tu historial.');
        this.cdr.markForCheck();
      },
    });
  }

  irAPaginaHistorial(p: number): void {
    this.paginaHistorial = p;
    this.cargarHistorial();
  }

  cancelar(r: Reserva): void {
    if (!confirm(`¿Cancelar tu reserva de “${r.libro.titulo}”?`)) return;
    this.error = '';
    this.api.cancelarReserva(r.id).subscribe({
      next: () => { this.mensaje = 'Reserva cancelada.'; this.cargar(); },
      error: (e) => { this.error = mensajeError(e, 'No se pudo cancelar la reserva.'); this.cdr.markForCheck(); },
    });
  }

  cancelarSolicitud(p: Prestamo): void {
    if (!confirm(`¿Cancelar tu solicitud de “${p.libro.titulo}”? El ejemplar quedará libre para otros lectores.`)) return;
    this.error = '';
    this.mensaje = '';
    this.cancelando = p.id;
    this.api.cancelarSolicitud(p.id).subscribe({
      next: () => { this.cancelando = null; this.mensaje = 'Solicitud cancelada.'; this.cargar(); },
      error: (e) => {
        this.cancelando = null;
        this.error = mensajeError(e, 'No se pudo cancelar la solicitud.');
        this.cdr.markForCheck();
      },
    });
  }

  esPorVencer(p: Prestamo): boolean {
    return porVencer(p, this.reglas?.diasAviso ?? 2);
  }

  /**
   * Muestra el botón solo si tiene sentido intentarlo. Las reglas completas (reservas de otros
   * lectores, plazo máximo) las valida el back-end y su mensaje se muestra si rechaza la renovación.
   */
  puedeRenovar(p: Prestamo): boolean {
    if (p.etapa !== 'ACTIVO' || p.vencido) return false;
    return !this.reglas || (p.renovaciones ?? 0) < this.reglas.maxRenovaciones;
  }

  renovar(p: Prestamo): void {
    const plazo = this.reglas ? ` hasta ${this.reglas.plazoMaximoDias} días desde hoy` : '';
    if (!confirm(`¿Renovar el préstamo de “${p.libro.titulo}”${plazo}?`)) return;
    this.error = '';
    this.mensaje = '';
    this.renovando = p.id;
    this.api.renovarPrestamo(p.id).subscribe({
      next: (r) => {
        this.renovando = null;
        this.mensaje = `Préstamo renovado. Nueva fecha de devolución: ${formatoFecha(r.fechaEstimada)}.`;
        this.cargar();
      },
      error: (e) => {
        this.renovando = null;
        this.error = mensajeError(e, 'No se pudo renovar el préstamo.');
        this.cdr.markForCheck();
      },
    });
  }

  cupoDisponible(p: Perfil): string {
    // prestamosActivos ya incluye las solicitudes por recoger.
    const libres = p.limitePrestamos - p.prestamosActivos;
    const detalle = this.reglas
      ? ` (máximo ${this.reglas.maxPrestamosActivos} a la vez, por hasta ${this.reglas.plazoMaximoDias} días)`
      : '';
    return `Puedes pedir ${libres} ${libres === 1 ? 'libro' : 'libros'} más${detalle}.`;
  }

  estadoPrestamo(p: Prestamo): string {
    if (p.etapa === 'CANCELADO') return 'CANCELADO';
    if (p.etapa === 'EXPIRADO') return 'NO RECOGIDO · EXPIRADO';
    if (p.etapa === 'POR_RECOGER') return 'POR RECOGER';
    if (p.etapa === 'DEVUELTO') return 'DEVUELTO';
    if (p.vencido) return `VENCIDO · ${p.diasRetraso} DÍA(S) DE RETRASO`;
    return this.esPorVencer(p) ? 'POR VENCER' : 'EN CURSO';
  }

  estadoReserva(r: Reserva): string {
    switch (r.estado) {
      case 'DISPONIBLE': return 'LISTO PARA RETIRAR';
      case 'PENDIENTE': return `EN ESPERA · PUESTO ${r.posicion ?? '-'}`;
      case 'COMPLETADA': return 'ENTREGADA';
      case 'EXPIRADA': return 'EXPIRADA';
      default: return 'CANCELADA';
    }
  }
}
