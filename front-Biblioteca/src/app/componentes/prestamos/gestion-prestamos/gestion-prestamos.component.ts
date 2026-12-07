import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Subscription } from 'rxjs';
import { ApiService } from '../../../servicios/api.service';
import {
  fechaLocal,
  formatoFecha,
  mensajeError,
  porVencer,
  soles,
  textoVence,
} from '../../../servicios/utilidades';
import {
  FiltroReserva,
  Lector,
  Libro,
  PorEntregar,
  Prestamo,
  Reglas,
  Reporte,
  Reserva,
} from '../../../modelos/modelos';
import { PaginadorComponent } from '../../compartidos/paginador.component';

type FiltroEstado =
  | 'TODOS'
  | 'POR_RECOGER'
  | 'ACTIVOS'
  | 'POR_VENCER'
  | 'VENCIDOS'
  | 'DEVUELTOS'
  | 'ANULADOS'
  | 'MULTAS'
  | 'MULTAS_PAGADAS'
  | 'CON_MULTA';

@Component({
  selector: 'app-gestion-prestamos',
  imports: [ReactiveFormsModule, RouterLink, PaginadorComponent],
  templateUrl: './gestion-prestamos.component.html',
  styleUrl: './gestion-prestamos.component.scss',
})
export class GestionPrestamosComponent implements OnInit, OnDestroy {
  private api = inject(ApiService);
  private fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly ruta = inject(ActivatedRoute);
  private suscripcionRuta?: Subscription;

  readonly soles = soles;
  readonly formatoFecha = formatoFecha;
  readonly filtros: { valor: FiltroEstado; texto: string }[] = [
    { valor: 'TODOS', texto: 'Todos' },
    { valor: 'POR_RECOGER', texto: 'Por recoger' },
    { valor: 'ACTIVOS', texto: 'En curso' },
    { valor: 'POR_VENCER', texto: 'Por vencer' },
    { valor: 'VENCIDOS', texto: 'Vencidos' },
    { valor: 'DEVUELTOS', texto: 'Devueltos' },
    { valor: 'ANULADOS', texto: 'Cancelados / expirados' },
    { valor: 'MULTAS', texto: 'Con multa' },
  ];

  vista: 'prestamos' | 'por-entregar' | 'reservas' = 'prestamos';
  prestamos: Prestamo[] = [];
  /** Reservas de la página actual (búsqueda, filtro y paginación en el servidor). */
  reservas: Reserva[] = [];
  readonly filtrosReserva: { valor: FiltroReserva; texto: string }[] = [
    { valor: 'ACTIVAS', texto: 'Activas' },
    { valor: 'PENDIENTE', texto: 'En cola' },
    { valor: 'DISPONIBLE', texto: 'Apartadas' },
    { valor: 'COMPLETADA', texto: 'Entregadas' },
    { valor: 'CANCELADA', texto: 'Canceladas' },
    { valor: 'EXPIRADA', texto: 'Expiradas' },
    { valor: 'TODAS', texto: 'Todas' },
  ];
  busquedaReservas = '';
  estadoReservas: FiltroReserva = 'ACTIVAS';
  paginaReservas = 0;
  totalReservas = 0;
  totalPaginasReservas = 0;
  private temporizadorReservas?: ReturnType<typeof setTimeout>;
  libros: Libro[] = [];
  indicadores: Reporte['indicadores'] | null = null;
  reglas: Reglas | null = null;

  busqueda = '';
  estado: FiltroEstado = 'TODOS';
  /** Historial de un lector (llega desde Lectores con ?lectorId=..&lector=..). */
  lectorId: number | null = null;
  lectorNombre = '';
  /** Filtro por fecha del préstamo: año y, opcional, mes (1-12). */
  anio: number | null = null;
  mes: number | null = null;
  readonly anios = Array.from({ length: 6 }, (_, i) => new Date().getFullYear() - i);
  readonly meses = [
    'Enero', 'Febrero', 'Marzo', 'Abril', 'Mayo', 'Junio',
    'Julio', 'Agosto', 'Septiembre', 'Octubre', 'Noviembre', 'Diciembre',
  ];
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;

  cargando = true;
  cargandoReservas = false;
  error = '';
  ok = '';

  // ---- Por entregar ----
  porEntregar: PorEntregar | null = null;
  dniEntrega = '';
  cargandoPorEntregar = false;
  errorPorEntregar = '';
  /** Reserva con ejemplar apartado que se está entregando (se piden los días). */
  entregaReserva: Reserva | null = null;

  // ---- Registro en mostrador ----
  modal = false;
  /** Lector encontrado por DNI en el formulario de registro. */
  lectorRegistro: Lector | null = null;
  buscandoLector = false;
  errorLector = '';
  editando: Prestamo | null = null;

  readonly hoy = fechaLocal();
  maxFecha = fechaLocal(14);
  plazoMaximo = 14;

  form = this.fb.nonNullable.group({
    libroId: ['', [Validators.required]],
    dni: ['', [Validators.required, Validators.pattern(/^\d{8}$/)]],
    fechaEstimada: [fechaLocal(14), [Validators.required]],
    observacion: [''],
  });
  formEdicion = this.fb.nonNullable.group({
    fechaEstimada: [''],
    observacion: [''],
  });
  formEntregaReserva = this.fb.nonNullable.group({
    diasPrestamo: [14, [Validators.required, Validators.min(1)]],
    observacion: [''],
  });

  ngOnInit(): void {
    this.api.reglas().subscribe({
      next: (r) => {
        this.reglas = r;
        this.plazoMaximo = r.plazoMaximoDias;
        this.maxFecha = fechaLocal(r.plazoMaximoDias);
        this.form.controls.fechaEstimada.setValue(this.maxFecha);
        this.formEntregaReserva.controls.diasPrestamo.setValidators([
          Validators.required,
          Validators.min(1),
          Validators.max(r.plazoMaximoDias),
        ]);
        this.cdr.markForCheck();
      },
    });
    this.suscripcionRuta = this.ruta.queryParamMap.subscribe((params) => {
      const id = Number(params.get('lectorId'));
      this.lectorId = Number.isInteger(id) && id > 0 ? id : null;
      this.lectorNombre = this.lectorId != null ? (params.get('lector') ?? '') : '';
      if (this.lectorId != null) this.vista = 'prestamos';
      this.pagina = 0;
      this.cargar();
    });
    this.cargarIndicadores();
    this.cargarReservas();
    this.cargarPorEntregar();
    this.cargarLibros();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
    clearTimeout(this.temporizadorReservas);
    this.suscripcionRuta?.unsubscribe();
  }

  // ---- Carga de datos ----

  cargar(): void {
    this.cargando = true;
    this.api
      .prestamosPagina({
        q: this.busqueda,
        estado: this.estado,
        lectorId: this.lectorId,
        anio: this.anio,
        mes: this.anio != null ? this.mes : null,
        pagina: this.pagina,
        tamano: this.tamano,
      })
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
    const filtro = {
      q: this.busquedaReservas,
      estado: this.estadoReservas,
      pagina: this.paginaReservas,
      tamano: this.tamano,
    };
    this.api.reservasPagina(filtro).subscribe({
      next: (p) => {
        this.reservas = p.contenido;
        this.totalReservas = p.total;
        this.totalPaginasReservas = p.totalPaginas;
        this.paginaReservas = p.pagina;
        this.cargandoReservas = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.cargandoReservas = false;
        this.mostrarError(e, 'No se pudieron cargar las reservas.');
      },
    });
  }

  buscarReservas(texto: string): void {
    this.busquedaReservas = texto;
    clearTimeout(this.temporizadorReservas);
    this.temporizadorReservas = setTimeout(() => {
      this.paginaReservas = 0;
      this.cargarReservas();
    }, 300);
  }

  filtrarReservas(estado: FiltroReserva): void {
    if (this.estadoReservas === estado) return;
    this.estadoReservas = estado;
    this.paginaReservas = 0;
    this.cargarReservas();
  }

  irAPaginaReservas(p: number): void {
    this.paginaReservas = p;
    this.cargarReservas();
  }

  etiquetaReserva(r: Reserva): string {
    switch (r.estado) {
      case 'DISPONIBLE':
        return `Ejemplar apartado hasta ${formatoFecha(r.fechaLimite)}`;
      case 'PENDIENTE':
        return `En cola · puesto ${r.posicion ?? '-'}`;
      case 'COMPLETADA':
        return 'Entregada';
      case 'EXPIRADA':
        return 'Expirada';
      default:
        return 'Cancelada';
    }
  }

  /** Solicitudes web por recoger y reservas apartadas; con DNI, solo las de ese lector. */
  cargarPorEntregar(): void {
    const dni = this.dniEntrega.trim();
    if (dni && !/^\d{8}$/.test(dni)) {
      this.errorPorEntregar = 'El DNI debe tener 8 dígitos.';
      return;
    }
    this.cargandoPorEntregar = true;
    this.errorPorEntregar = '';
    this.api.porEntregar(dni).subscribe({
      next: (r) => {
        this.porEntregar = r;
        this.cargandoPorEntregar = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.porEntregar = null;
        this.cargandoPorEntregar = false;
        this.errorPorEntregar = mensajeError(e, 'No se pudo consultar lo pendiente de entrega.');
        this.cdr.markForCheck();
      },
    });
  }

  limpiarDniEntrega(): void {
    this.dniEntrega = '';
    this.cargarPorEntregar();
  }

  get pendientesDeEntrega(): number {
    return (this.porEntregar?.solicitudes.length ?? 0) + (this.porEntregar?.reservas.length ?? 0);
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
    this.cargarPorEntregar();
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

  /** Cambia el año o el mes del filtro de fecha ('' = todos). Sin año, el mes no se aplica. */
  filtrarFecha(campo: 'anio' | 'mes', valor: string): void {
    const n = valor === '' ? null : Number(valor);
    if (campo === 'anio') this.anio = n;
    else this.mes = n;
    this.pagina = 0;
    this.cargar();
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

  // ---- Registro en mostrador ----

  abrirRegistro(): void {
    this.limpiarAvisos();
    this.lectorRegistro = null;
    this.errorLector = '';
    this.form.reset({ libroId: '', dni: '', fechaEstimada: this.maxFecha, observacion: '' });
    this.modal = true;
  }

  buscarLector(): void {
    const control = this.form.controls.dni;
    control.markAsTouched();
    this.lectorRegistro = null;
    this.errorLector = '';
    if (control.invalid) return;
    this.buscandoLector = true;
    this.api.lectorPorDni(control.value.trim()).subscribe({
      next: (l) => {
        this.buscandoLector = false;
        this.lectorRegistro = l;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.buscandoLector = false;
        this.errorLector = mensajeError(e, 'No se encontró al lector.');
        this.cdr.markForCheck();
      },
    });
  }

  registrar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    if (!this.lectorRegistro || this.lectorRegistro.dni !== v.dni.trim()) {
      this.errorLector = 'Busca al lector por su DNI antes de confirmar.';
      return;
    }
    this.limpiarAvisos();
    this.api
      .crearPrestamo({
        libroId: Number(v.libroId),
        lectorId: this.lectorRegistro.id,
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

  // ---- Entrega en mostrador ----

  entregarSolicitud(p: Prestamo): void {
    const dias = p.diasPrestamo ?? this.plazoMaximo;
    const pregunta =
      `¿Entregar “${p.libro.titulo}” a ${p.lector.nombreCompleto} (DNI ${p.lector.dni ?? '—'})? ` +
      `El préstamo empieza hoy y vence el ${formatoFecha(fechaLocal(dias))} (${dias} días).`;
    if (!confirm(pregunta)) return;
    this.limpiarAvisos();
    this.api.entregarSolicitud(p.id).subscribe({
      next: (r) => {
        this.ok = `Entregado. Devolución hasta el ${formatoFecha(r.fechaEstimada)}.`;
        this.recargarTodo();
      },
      error: (e) => {
        this.mostrarError(e, 'No se pudo registrar la entrega.');
        this.recargarTodo(); // una solicitud vencida pasa a EXPIRADO
      },
    });
  }

  cancelarSolicitud(p: Prestamo): void {
    if (!confirm(`¿Cancelar la solicitud de “${p.libro.titulo}” de ${p.lector.nombreCompleto}? El ejemplar se liberará.`))
      return;
    this.limpiarAvisos();
    this.api.cancelarSolicitud(p.id).subscribe({
      next: () => {
        this.ok = 'Solicitud cancelada; el ejemplar quedó libre.';
        this.recargarTodo();
      },
      error: (e) => this.mostrarError(e, 'No se pudo cancelar la solicitud.'),
    });
  }

  /** Abre el diálogo para entregar el ejemplar apartado por una reserva. */
  abrirEntregaReserva(r: Reserva): void {
    this.limpiarAvisos();
    this.entregaReserva = r;
    this.formEntregaReserva.reset({ diasPrestamo: this.plazoMaximo, observacion: '' });
  }

  confirmarEntregaReserva(): void {
    const r = this.entregaReserva;
    if (!r || this.formEntregaReserva.invalid) {
      this.formEntregaReserva.markAllAsTouched();
      return;
    }
    const v = this.formEntregaReserva.getRawValue();
    this.limpiarAvisos();
    this.api
      .entregarReserva(r.id, { diasPrestamo: Number(v.diasPrestamo), observacion: v.observacion.trim() || undefined })
      .subscribe({
        next: (p) => {
          this.entregaReserva = null;
          this.ok = `Reserva entregada. Devolución hasta el ${formatoFecha(p.fechaEstimada)}.`;
          this.recargarTodo();
        },
        error: (e) => this.mostrarError(e, 'No se pudo entregar la reserva.'),
      });
  }

  // ---- Préstamos ----

  abrirEdicion(p: Prestamo): void {
    this.limpiarAvisos();
    this.editando = p;
    this.formEdicion.reset({ fechaEstimada: p.fechaEstimada ?? '', observacion: p.observacion ?? '' });
  }

  /** Solo los préstamos entregados tienen fecha de devolución editable. */
  conFecha(p: Prestamo): boolean {
    return p.etapa === 'ACTIVO' || p.etapa === 'DEVUELTO';
  }

  guardarEdicion(): void {
    if (!this.editando) return;
    const v = this.formEdicion.getRawValue();
    const conFecha = this.conFecha(this.editando);
    if (conFecha && !v.fechaEstimada) {
      this.error = 'Indica la fecha de devolución.';
      return;
    }
    this.api
      .actualizarPrestamo(this.editando.id, {
        fechaEstimada: conFecha ? v.fechaEstimada : null,
        observacion: v.observacion,
      })
      .subscribe({
        next: () => {
          this.editando = null;
          this.ok = 'Préstamo actualizado.';
          this.cargar();
          this.cargarIndicadores();
        },
        error: (e) => this.mostrarError(e, 'No se pudo actualizar el préstamo.'),
      });
  }

  esPorVencer(p: Prestamo): boolean {
    return p.etapa === 'ACTIVO' && porVencer(p, this.reglas?.diasAviso ?? 2);
  }

  /** El botón se oculta si ya no aplica; el resto de reglas (reservas, plazo) las valida la API. */
  puedeRenovar(p: Prestamo): boolean {
    if (p.etapa !== 'ACTIVO' || p.vencido) return false;
    return !this.reglas || (p.renovaciones ?? 0) < this.reglas.maxRenovaciones;
  }

  renovar(p: Prestamo): void {
    if (!confirm(`¿Renovar el préstamo de “${p.libro.titulo}” hasta el ${formatoFecha(this.maxFecha)}?`)) return;
    this.limpiarAvisos();
    this.api.renovarPrestamo(p.id).subscribe({
      next: (r) => {
        this.ok = `Préstamo renovado hasta el ${formatoFecha(r.fechaEstimada)}.`;
        this.cargar();
        this.cargarIndicadores();
      },
      error: (e) => this.mostrarError(e, 'No se pudo renovar el préstamo.'),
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
    if (!confirm(`¿Registrar el pago de ${soles(p.multa)} de ${p.lector.nombreCompleto}?`)) return;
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
    const ocupaEjemplar = p.etapa === 'ACTIVO' || p.etapa === 'POR_RECOGER';
    const extra = ocupaEjemplar ? ' El ejemplar volverá a estar disponible.' : '';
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
    if (!confirm(`¿Cancelar la reserva de “${r.libro.titulo}” de ${r.lector.nombreCompleto}?`)) return;
    this.limpiarAvisos();
    this.api.cancelarReserva(r.id).subscribe({
      next: () => {
        this.ok = 'Reserva cancelada.';
        // Con el filtro de activas, la reserva cancelada sale de la página.
        if (this.reservas.length === 1 && this.paginaReservas > 0) this.paginaReservas--;
        this.recargarTodo();
      },
      error: (e) => this.mostrarError(e, 'No se pudo cancelar la reserva.'),
    });
  }

  etiquetaEstado(p: Prestamo): string {
    switch (p.estado) {
      case 'POR_RECOGER':
        return 'Por recoger';
      case 'CANCELADO':
        return 'Cancelado';
      case 'EXPIRADO':
        return 'Expirado (no recogido)';
      case 'DEVUELTO':
        return 'Devuelto';
      case 'VENCIDO':
        return `Vencido · ${p.diasRetraso} d`;
      default:
        return this.esPorVencer(p) ? `Por vencer · ${textoVence(p.diasParaVencer).toLowerCase()}` : 'En curso';
    }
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
