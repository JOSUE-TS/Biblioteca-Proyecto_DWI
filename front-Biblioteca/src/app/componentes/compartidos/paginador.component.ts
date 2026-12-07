import { Component, computed, input, output } from '@angular/core';
import { paginasVisibles } from '../../servicios/utilidades';

/** Paginador reutilizable: muestra el rango actual y botones de página. */
@Component({
  selector: 'app-paginador',
  template: `
    @if (totalPaginas() > 1 || total() > 0) {
      <nav class="pager" aria-label="Paginación">
        <span class="pager-info">
          {{ desde() }}–{{ hasta() }} de {{ total() }} {{ etiqueta() }}
        </span>
        @if (totalPaginas() > 1) {
          <div class="pager-buttons">
            <button type="button" [disabled]="pagina() === 0" (click)="ir(pagina() - 1)" aria-label="Página anterior">‹</button>
            @for (p of paginas(); track $index) {
              @if (p < 0) {
                <span class="pager-gap">…</span>
              } @else {
                <button
                  type="button"
                  [class.active]="p === pagina()"
                  [attr.aria-current]="p === pagina() ? 'page' : null"
                  (click)="ir(p)"
                >
                  {{ p + 1 }}
                </button>
              }
            }
            <button type="button" [disabled]="pagina() >= totalPaginas() - 1" (click)="ir(pagina() + 1)" aria-label="Página siguiente">›</button>
          </div>
        }
      </nav>
    }
  `,
})
export class PaginadorComponent {
  readonly pagina = input(0);
  readonly totalPaginas = input(0);
  readonly total = input(0);
  readonly tamano = input(10);
  readonly etiqueta = input('registros');
  readonly cambiar = output<number>();

  readonly paginas = computed(() => paginasVisibles(this.pagina(), this.totalPaginas()));
  readonly desde = computed(() => (this.total() === 0 ? 0 : this.pagina() * this.tamano() + 1));
  readonly hasta = computed(() => Math.min(this.total(), (this.pagina() + 1) * this.tamano()));

  ir(p: number): void {
    if (p >= 0 && p < this.totalPaginas() && p !== this.pagina()) this.cambiar.emit(p);
  }
}
