import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../../../servicios/api.service';
import { fechaLocal, mensajeError, soles } from '../../../servicios/utilidades';
import { Libro, Prestamo, Reglas, Reporte, Reserva, Usuario } from '../../../modelos/modelos';
import { PaginadorComponent } from '../../compartidos/paginador.component';

type FiltroEstado = 'TODOS' | 'ACTIVOS' | 'VENCIDOS' | 'DEVUELTOS' | 'MULTAS';

@Component({
  selector: 'app-gestion-prestamos',
  imports: [ReactiveFormsModule, PaginadorComponent],
  templateUrl: './gestion-prestamos.component.html',
  styleUrl: './gestion-prestamos.component.scss',
})
export class GestionPrestamosComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  private fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);

  readonly soles = soles;
  readonly filtros: { valor: FiltroEstado; texto: string }[] = [
    { valor: 'TODOS', texto: 'Todos' },
    { valor: 'ACTIVOS', texto: 'En curso' },
    { valor: 'VENCIDOS', texto: 'Vencidos' },
    { valor: 'DEVUELTOS', texto: 'Devueltos' },
    { valor: 'MULTAS', texto: 'Con multa' },
  ];

  vista: 'prestamos' | 'reservas' = 'prestamos';
  prestamos: Prestamo[] = [];
  reservas: Reserva[] = [];
  usuarios: Usuario[] = [];
  libros: Libro[] = [];
  indicadores: Reporte['indicadores'] | null = null;
  reglas: Reglas | null = null;

  busqueda = '';
  estado: FiltroEstado = 'TODOS';
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;

  cargando = true;
  cargandoReservas = false;
  error = '';
  ok = '';
  modal = false;
  editando: Prestamo | null = null;

  readonly hoy = fechaLocal();
  maxFecha = fechaLocal(14);

  form = this.fb.nonNullable.group({
    libroId: ['', [Validators.required]],
    usuarioId: ['', [Validators.required]],
    fechaEstimada: [fechaLocal(14), [Validators.required]],
    observacion: [''],
  });
  formEdicion = this.fb.nonNullable.group({
    fechaEstimada: ['', [Validators.required]],
    observacion: [''],
  });

  ngOnInit(): void {
    this.api.reglas().subscribe({
      next: (r) => {
        this.reglas = r;
        this.maxFecha = fechaLocal(r.plazoMaximoDias);
        this.form.controls.fechaEstimada.setValue(this.maxFecha);
        this.cdr.markForCheck();
      },
    });
    this.cargar();
    this.cargarIndicadores();
    this.cargarReservas();
    this.api.usuarios().subscribe({
      next: (d) => {
        this.usuarios = d.filter((u) => u.rol === 'LECTOR');
        this.cdr.markForCheck();
      },
      error: (e) => this.mostrarError(e, 'No se pudieron cargar los usuarios.'),
    });
    this.cargarLibros();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  // ---- Carga de datos ----

  cargar(): void {
    this.cargando = true;
    this.api
      .prestamosPagina({ q: this.busqueda, estado: this.estado, pagina: this.pagina, tamano: this.tamano })
      .subscribe({
        next: (p) => {
          this.prestamos = p.contenido;
          this.total = p.total;
          this.totalPaginas = p.totalPaginas;
          this.pagina = p.pagina;
          this.cargando = false;
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.cargando = false;
          this.mostrarError(e, 'No se pudieron cargar los préstamos.');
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

  cargarReservas(): void {
    this.cargandoReservas = true;
    this.api.reservas().subscribe({
      next: (r) => {
        this.reservas = r;
        this.cargandoReservas = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.cargandoReservas = false;
        this.mostrarError(e, 'No se pudieron cargar las reservas.');
      },
    });
  }

  cargarLibros(): void {
    this.api.libros().subscribe({
      next: (d) => {
        this.libros = d.filter((l) => l.ejemplaresDisponibles > 0);
        this.cdr.markForCheck();
      },
      error: (e) => this.mostrarError(e, 'No se pudieron cargar los libros disponibles.'),
    });
  }

  private recargarTodo(): void {
    this.cargar();
    this.cargarIndicadores();
    this.cargarReservas();
    this.cargarLibros();
  }

  // ---- Búsqueda, filtros y paginación ----

  buscar(texto: string): void {
    this.busqueda = texto;
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => {
      this.pagina = 0;
      this.cargar();
    }, 300);
  }

  filtrar(estado: FiltroEstado): void {
    if (this.estado === estado) return;
    this.estado = estado;
    this.pagina = 0;
    this.cargar();
  }

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
  }

  // ---- Acciones ----

  abrirRegistro(): void {
    this.limpiarAvisos();
    this.form.reset({ libroId: '', usuarioId: '', fechaEstimada: this.maxFecha, observacion: '' });
    this.modal = true;
  }

  registrar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.limpiarAvisos();
    this.api
      .crearPrestamo({
        libroId: Number(v.libroId),
        usuarioId: Number(v.usuarioId),
        fechaEstimada: v.fechaEstimada,
        observacion: v.observacion,
      })
      .subscribe({
        next: () => {
          this.modal = false;
          this.ok = 'Préstamo registrado correctamente.';
          this.recargarTodo();
        },
        error: (e) => this.mostrarError(e, 'No se pudo registrar el préstamo.'),
      });
  }

  abrirEdicion(p: Prestamo): void {
    this.limpiarAvisos();
    this.editando = p;
    this.formEdicion.reset({ fechaEstimada: p.fechaEstimada, observacion: p.observacion ?? '' });
  }

  guardarEdicion(): void {
    if (!this.editando || this.formEdicion.invalid) {
      this.formEdicion.markAllAsTouched();
      return;
    }
    const v = this.formEdicion.getRawValue();
    this.api.actualizarPrestamo(this.editando.id, v).subscribe({
      next: () => {
        this.editando = null;
        this.ok = 'Préstamo actualizado.';
        this.cargar();
        this.cargarIndicadores();
      },
      error: (e) => this.mostrarError(e, 'No se pudo actualizar el préstamo.'),
    });
  }

  devolver(p: Prestamo): void {
    const aviso = p.vencido
      ? `“${p.libro.titulo}” tiene ${p.diasRetraso} día(s) de retraso. Se registrará una multa de ${soles(
          p.diasRetraso * (this.reglas?.multaPorDia ?? 0),
        )}. ¿Registrar la devolución?`
      : `¿Registrar la devolución de “${p.libro.titulo}”?`;
    if (!confirm(aviso)) return;
    this.limpiarAvisos();
    this.api.devolver(p.id).subscribe({
      next: (r) => {
        this.ok = r.multaPendiente
          ? `Devolución registrada con una multa de ${soles(r.multa)}.`
          : 'Devolución registrada.';
        this.recargarTodo();
      },
      error: (e) => this.mostrarError(e, 'No se pudo registrar la devolución.'),
    });
  }

  pagarMulta(p: Prestamo): void {
    if (!confirm(`¿Registrar el pago de ${soles(p.multa)} de ${p.usuario.nombre} ${p.usuario.apellido}?`)) return;
    this.limpiarAvisos();
    this.api.pagarMulta(p.id).subscribe({
      next: () => {
        this.ok = 'Pago de multa registrado.';
        this.cargar();
        this.cargarIndicadores();
      },
      error: (e) => this.mostrarError(e, 'No se pudo registrar el pago.'),
    });
  }

  eliminar(p: Prestamo): void {
    const extra = p.fechaDevolucion ? '' : ' El ejemplar volverá a estar disponible.';
    if (!confirm(`¿Eliminar el préstamo de “${p.libro.titulo}”?${extra}`)) return;
    this.limpiarAvisos();
    this.api.borrarPrestamo(p.id).subscribe({
      next: () => {
        this.ok = 'Préstamo eliminado.';
        if (this.prestamos.length === 1 && this.pagina > 0) this.pagina--;
        this.recargarTodo();
      },
      error: (e) => this.mostrarError(e, 'No se pudo eliminar el préstamo.'),
    });
  }

  cancelarReserva(r: Reserva): void {
    if (!confirm(`¿Cancelar la reserva de “${r.libro.titulo}” de ${r.usuario.nombre} ${r.usuario.apellido}?`)) return;
    this.limpiarAvisos();
    this.api.cancelarReserva(r.id).subscribe({
      next: () => {
        this.ok = 'Reserva cancelada.';
        this.cargarReservas();
        this.cargarIndicadores();
        this.cargarLibros();
      },
      error: (e) => this.mostrarError(e, 'No se pudo cancelar la reserva.'),
    });
  }

  /** Carga en el formulario de registro el libro y lector de una reserva con ejemplar apartado. */
  entregarReserva(r: Reserva): void {
    this.limpiarAvisos();
    if (!this.libros.some((l) => l.id === r.libro.id)) this.libros = [r.libro, ...this.libros];
    this.form.reset({
      libroId: String(r.libro.id),
      usuarioId: String(r.usuario.id),
      fechaEstimada: this.maxFecha,
      observacion: 'Entrega de reserva',
    });
    this.modal = true;
  }

  etiquetaEstado(p: Prestamo): string {
    if (p.estado === 'DEVUELTO') return 'Devuelto';
    if (p.estado === 'VENCIDO') return `Vencido · ${p.diasRetraso} d`;
    return 'En curso';
  }

  private limpiarAvisos(): void {
    this.error = '';
    this.ok = '';
  }

  private mostrarError(e: unknown, porDefecto: string): void {
    this.error = mensajeError(e, porDefecto);
    this.cdr.markForCheck();
  }
}
