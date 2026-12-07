import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, DatosLector } from '../../../servicios/api.service';
import { EstadoLector, Lector } from '../../../modelos/modelos';
import { mensajeError } from '../../../servicios/utilidades';
import { PaginadorComponent } from '../../compartidos/paginador.component';

/** Lectores (clientes): registro en mostrador, edición y suspensión. */
@Component({
  selector: 'app-gestion-lectores',
  imports: [ReactiveFormsModule, RouterLink, PaginadorComponent],
  templateUrl: './gestion-lectores.component.html',
  styleUrl: '../../usuarios/gestion-usuarios/gestion-usuarios.component.scss',
})
export class GestionLectoresComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);

  lectores: Lector[] = [];
  busqueda = '';
  estado: 'TODOS' | EstadoLector = 'TODOS';
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;
  editando?: Lector;
  cargando = true;
  guardando = false;
  error = '';
  mensaje = '';

  readonly form = this.fb.nonNullable.group({
    nombres: ['', [Validators.required, Validators.maxLength(80)]],
    apellidos: ['', [Validators.required, Validators.maxLength(80)]],
    dni: ['', [Validators.required, Validators.pattern(/^\d{8}$/)]],
    telefono: ['', [Validators.pattern(/^[0-9 +()-]{6,20}$/)]],
    correo: ['', [Validators.email, Validators.maxLength(120)]],
  });

  ngOnInit(): void {
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.api
      .lectoresPagina({ q: this.busqueda, estado: this.estado, pagina: this.pagina, tamano: this.tamano })
      .subscribe({
        next: (p) => {
          this.lectores = p.contenido;
          this.total = p.total;
          this.totalPaginas = p.totalPaginas;
          this.pagina = p.pagina;
          this.cargando = false;
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.error = mensajeError(e, 'No se pudieron cargar los lectores.');
          this.cargando = false;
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

  filtrarEstado(estado: string): void {
    this.estado = estado as 'TODOS' | EstadoLector;
    this.pagina = 0;
    this.cargar();
  }

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
  }

  editar(l: Lector): void {
    this.editando = l;
    this.mensaje = '';
    this.error = '';
    this.form.setValue({
      nombres: l.nombres,
      apellidos: l.apellidos,
      dni: l.dni ?? '',
      telefono: l.telefono ?? '',
      correo: l.correo ?? '',
    });
  }

  cancelarEdicion(): void {
    this.editando = undefined;
    this.form.reset();
    this.error = '';
  }

  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.guardando = true;
    this.error = '';
    this.mensaje = '';
    const v = this.form.getRawValue();
    const datos: DatosLector = {
      nombres: v.nombres.trim(),
      apellidos: v.apellidos.trim(),
      dni: v.dni.trim(),
      telefono: v.telefono.trim() || null,
      correo: v.correo.trim() || null,
    };
    const eraEdicion = !!this.editando;
    this.api.guardarLector(datos, this.editando?.id).subscribe({
      next: (l) => {
        this.guardando = false;
        this.mensaje = eraEdicion
          ? `Datos de ${l.nombreCompleto} actualizados.`
          : `Lector registrado con el código ${l.codigo}.`;
        this.cancelarEdicion();
        this.cargar();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.guardando = false;
        this.error = mensajeError(e, 'No se pudo guardar el lector. Revisa los datos e inténtalo de nuevo.');
        this.cdr.markForCheck();
      },
    });
  }

  cambiarEstado(l: Lector): void {
    const suspender = !l.suspendido;
    const pregunta = suspender
      ? `¿Suspender a ${l.nombreCompleto}? No podrá pedir ni reservar libros hasta que lo reactives.`
      : `¿Reactivar a ${l.nombreCompleto}?`;
    if (!confirm(pregunta)) return;
    this.error = '';
    this.mensaje = '';
    this.api.cambiarEstadoLector(l.id, suspender ? 'SUSPENDIDO' : 'ACTIVO').subscribe({
      next: (actualizado) => {
        this.mensaje = suspender
          ? `${actualizado.nombreCompleto} quedó suspendido.`
          : `${actualizado.nombreCompleto} está activo nuevamente.`;
        this.cargar();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo cambiar el estado del lector.');
        this.cdr.markForCheck();
      },
    });
  }
}
