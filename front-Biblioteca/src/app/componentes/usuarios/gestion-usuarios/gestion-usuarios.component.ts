import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService, DatosCuenta } from '../../../servicios/api.service';
import { AuthService } from '../../../servicios/auth.service';
import { Usuario } from '../../../modelos/modelos';
import { mensajeError } from '../../../servicios/utilidades';
import { PaginadorComponent } from '../../compartidos/paginador.component';

@Component({
  selector: 'app-gestion-usuarios',
  imports: [ReactiveFormsModule, RouterLink, PaginadorComponent],
  templateUrl: './gestion-usuarios.component.html',
  styleUrl: './gestion-usuarios.component.scss',
})
export class GestionUsuariosComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly auth = inject(AuthService);

  /** Usuarios de la página actual (búsqueda y paginación en el servidor). */
  filtrados: Usuario[] = [];
  busqueda = '';
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;
  editando?: number;
  /** Lector enlazado a la cuenta en edición. */
  lectorActual: Usuario['lector'] = null;
  cargando = true;
  guardando = false;
  error = '';
  mensaje = '';

  /**
   * Solo datos de acceso. Los datos personales están en el lector (pantalla Lectores);
   * una cuenta LECTOR se enlaza al lector con el DNI indicado.
   */
  readonly form = this.fb.nonNullable.group({
    dni: ['', [Validators.required, Validators.pattern(/^\d{8}$/)]],
    email: ['', [Validators.required, Validators.email]],
    clave: ['', [Validators.minLength(8)]],
    rol: ['LECTOR' as Usuario['rol'], [Validators.required]],
  });

  ngOnInit(): void {
    this.prepararClave();
    // Las cuentas LECTOR necesitan el DNI de su lector; las ADMIN no se enlazan.
    this.form.controls.rol.valueChanges.subscribe(() => this.prepararDni());
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.api.usuariosPagina({ q: this.busqueda, pagina: this.pagina, tamano: this.tamano }).subscribe({
      next: (p) => {
        this.filtrados = p.contenido;
        this.total = p.total;
        this.totalPaginas = p.totalPaginas;
        this.pagina = p.pagina;
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar los usuarios.');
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

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
  }

  esYo(u: Usuario): boolean {
    return u.email === this.auth.email();
  }

  editar(u: Usuario): void {
    this.form.controls.rol.enable();
    this.form.controls.email.enable();
    this.editando = u.id;
    this.lectorActual = u.lector ?? null;
    this.mensaje = '';
    this.error = '';
    this.form.setValue({
      dni: u.lector?.dni ?? '',
      email: u.email,
      clave: '',
      rol: u.rol,
    });
    this.prepararClave();
    this.prepararDni();
    // Un administrador no puede quitarse su propio rol ni cambiar su correo con la sesión abierta.
    if (this.esYo(u)) {
      this.form.controls.rol.disable();
      this.form.controls.email.disable();
    }
  }

  cancelarEdicion(): void {
    this.editando = undefined;
    this.lectorActual = null;
    this.form.reset();
    this.form.controls.rol.enable();
    this.form.controls.email.enable();
    this.error = '';
    this.prepararClave();
    this.prepararDni();
  }

  private prepararDni(): void {
    const dni = this.form.controls.dni;
    // Un lector antiguo sin DNI puede seguir editándose: se conserva su enlace.
    const sinDniPrevio = !!this.lectorActual && !this.lectorActual.dni;
    const patron = Validators.pattern(/^\d{8}$/);
    dni.setValidators(
      this.form.controls.rol.value === 'ADMIN' || sinDniPrevio ? [patron] : [Validators.required, patron],
    );
    dni.updateValueAndValidity({ emitEvent: false });
  }

  /** La contraseña es obligatoria al crear y opcional al editar. */
  private prepararClave(): void {
    const clave = this.form.controls.clave;
    clave.setValidators(
      this.editando ? [Validators.minLength(8)] : [Validators.required, Validators.minLength(8)],
    );
    clave.updateValueAndValidity();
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
    const datos: DatosCuenta = {
      email: v.email.trim(),
      rol: v.rol,
      dniLector: v.rol === 'LECTOR' ? v.dni.trim() || null : null,
    };
    if (v.clave) datos.clave = v.clave;
    const eraEdicion = !!this.editando;
    this.api.guardarUsuario(datos, this.editando).subscribe({
      next: () => {
        this.guardando = false;
        this.mensaje = eraEdicion ? 'Cuenta actualizada.' : 'Cuenta creada.';
        this.cancelarEdicion();
        this.cargar();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.guardando = false;
        this.error = mensajeError(e, 'No se pudo guardar la cuenta. Revisa los datos e inténtalo de nuevo.');
        this.cdr.markForCheck();
      },
    });
  }

  borrar(u: Usuario): void {
    if (this.esYo(u)) return;
    const aviso = u.lector
      ? `¿Eliminar la cuenta ${u.email}? El lector ${u.lector.nombreCompleto} y su historial se conservan.`
      : `¿Eliminar la cuenta ${u.email}?`;
    if (!confirm(aviso)) return;
    this.error = '';
    this.mensaje = '';
    this.api.borrarUsuario(u.id).subscribe({
      next: () => {
        this.mensaje = 'Cuenta eliminada.';
        if (this.editando === u.id) this.cancelarEdicion();
        if (this.filtrados.length === 1 && this.pagina > 0) this.pagina--;
        this.cargar();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo eliminar la cuenta.');
        this.cdr.markForCheck();
      },
    });
  }
}
