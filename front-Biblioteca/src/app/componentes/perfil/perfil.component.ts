import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../servicios/api.service';
import { AuthService } from '../../servicios/auth.service';
import { mensajeError, soles } from '../../servicios/utilidades';
import { Perfil } from '../../modelos/modelos';

/** Las dos contraseñas nuevas deben coincidir. */
function clavesIguales(grupo: AbstractControl): ValidationErrors | null {
  const nueva = grupo.get('claveNueva')?.value;
  const repetir = grupo.get('repetir')?.value;
  return nueva && repetir && nueva !== repetir ? { distintas: true } : null;
}

@Component({
  selector: 'app-perfil',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <section class="form-page profile">
      <div class="form-heading">
        <h1>Mi perfil</h1>
        <p>Tus datos de cuenta, el estado de tus préstamos y tu contraseña.</p>
      </div>

      @if (perfil; as p) {
        @if (!auth.esAdmin()) {
          @if (!p.puedePedirPrestamos && p.motivoBloqueo) {
            <p class="account-alert">{{ p.motivoBloqueo }}</p>
          }
          <div class="loan-stats summary">
            <article><small>PRÉSTAMOS ACTIVOS</small><strong>{{ p.prestamosActivos }} / {{ p.limitePrestamos }}</strong></article>
            <article><small>VENCIDOS</small><strong [class.alert-number]="p.prestamosVencidos > 0">{{ p.prestamosVencidos }}</strong></article>
            <article><small>MULTAS PENDIENTES</small><strong [class.alert-number]="p.deudaPendiente > 0">{{ soles(p.deudaPendiente) }}</strong></article>
            <article><small>RESERVAS ACTIVAS</small><strong>{{ p.reservasActivas }}</strong></article>
          </div>
          <a class="link" routerLink="/mis-prestamos">Ver mis préstamos y reservas →</a>
        }

        <div class="profile-grid">
          <form class="form-card" [formGroup]="datos" (ngSubmit)="guardarDatos()">
            <h2>Datos personales</h2>
            <dl>
              <div><dt>Correo</dt><dd>{{ p.usuario.email }}</dd></div>
              <div><dt>Código</dt><dd>{{ p.usuario.codigo }}</dd></div>
              <div><dt>DNI</dt><dd>{{ p.usuario.dni || 'Sin registrar' }}</dd></div>
              <div><dt>Rol</dt><dd>{{ p.usuario.rol === 'ADMIN' ? 'Administrador' : 'Lector' }}</dd></div>
            </dl>
            <div class="fields">
              <label>Nombre<input formControlName="nombre" maxlength="80" autocomplete="given-name" />
                @if (datos.controls.nombre.touched && datos.controls.nombre.invalid) { <small>Escribe tu nombre.</small> }
              </label>
              <label>Apellido<input formControlName="apellido" maxlength="80" autocomplete="family-name" />
                @if (datos.controls.apellido.touched && datos.controls.apellido.invalid) { <small>Escribe tu apellido.</small> }
              </label>
              @if (!p.usuario.dni) {
                <label>DNI<input formControlName="dni" inputmode="numeric" maxlength="8" placeholder="8 dígitos" autocomplete="off" />
                  @if (datos.controls.dni.touched && datos.controls.dni.invalid) { <small>El DNI debe tener 8 dígitos.</small> }
                  <span class="hint-dni">Solo puedes registrarlo una vez. Para corregirlo, acude al bibliotecario.</span>
                </label>
              }
            </div>
            @if (okDatos) { <p class="ok">{{ okDatos }}</p> }
            @if (errorDatos) { <p class="error">{{ errorDatos }}</p> }
            <div class="actions"><button class="save" [disabled]="guardandoDatos">{{ guardandoDatos ? 'Guardando…' : 'Guardar datos' }}</button></div>
          </form>

          <form class="form-card" [formGroup]="clave" (ngSubmit)="cambiarClave()">
            <h2>Cambiar contraseña</h2>
            <p class="hint">Usa al menos 8 caracteres. Necesitas tu contraseña actual.</p>
            <div class="fields">
              <label>Contraseña actual<input type="password" formControlName="claveActual" autocomplete="current-password" /></label>
              <label>Nueva contraseña<input type="password" formControlName="claveNueva" autocomplete="new-password" />
                @if (clave.controls.claveNueva.touched && clave.controls.claveNueva.invalid) { <small>Mínimo 8 caracteres.</small> }
              </label>
              <label>Repite la nueva contraseña<input type="password" formControlName="repetir" autocomplete="new-password" />
                @if (clave.controls.repetir.touched && clave.hasError('distintas')) { <small>Las contraseñas no coinciden.</small> }
              </label>
            </div>
            @if (okClave) { <p class="ok">{{ okClave }}</p> }
            @if (errorClave) { <p class="error">{{ errorClave }}</p> }
            <div class="actions"><button class="save" [disabled]="guardandoClave">{{ guardandoClave ? 'Actualizando…' : 'Cambiar contraseña' }}</button></div>
          </form>
        </div>
      } @else if (error) {
        <p class="error">{{ error }}</p>
      } @else {
        <p class="loading">Cargando tu perfil…</p>
      }
    </section>
  `,
  styles: [`
    :host{display:block}
    .summary{display:grid;grid-template-columns:repeat(4,1fr);margin:0 0 12px !important}
    .summary article{display:grid;gap:6px}
    .summary small{font-size:9px;letter-spacing:.13em}
    .alert-number{color:#a94730 !important}
    .link{display:inline-block;margin-bottom:22px;color:#a33620;font-size:12px;font-weight:600;text-decoration:none}
    .profile-grid{display:grid;grid-template-columns:1fr 1fr;gap:18px;align-items:start}
    .form-card h2{margin:0 0 14px}
    dl{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin:0 0 18px;padding-bottom:16px;border-bottom:1px solid #e2dccf}
    dt{font-size:9px;letter-spacing:.1em;text-transform:uppercase;color:#80857d}
    dd{margin:5px 0 0;font-size:12px;color:#242a25;word-break:break-word}
    .fields{display:grid;gap:12px}
    .fields label{display:grid;gap:6px;font-size:12px}
    .fields input{height:40px;padding:0 11px}
    .fields small{color:#9b4234;font-size:10px}
    .hint{font-size:11px;margin:-6px 0 14px}
    .hint-dni{font-size:10px;color:#686c66;font-weight:400}
    dl{grid-template-columns:repeat(2,1fr) !important}
    .ok,.error{padding:10px 12px;font-size:12px;margin:14px 0 0}
    .error{background:#fff0ed;color:#9b4234}
    .actions{display:flex;justify-content:flex-end;margin-top:16px;padding-top:14px;border-top:1px solid}
    .save{border:0;padding:11px 16px;font-size:12px;font-weight:600;cursor:pointer}
    .save:disabled{opacity:.6;cursor:default}
    .loading{color:#686c66}
    @media(max-width:900px){.profile-grid{grid-template-columns:1fr}.summary{grid-template-columns:repeat(2,1fr)}}
  `],
})
export class PerfilComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  readonly auth = inject(AuthService);
  readonly soles = soles;

  perfil: Perfil | null = null;
  error = '';
  okDatos = '';
  errorDatos = '';
  okClave = '';
  errorClave = '';
  guardandoDatos = false;
  guardandoClave = false;

  readonly datos = this.fb.nonNullable.group({
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    apellido: ['', [Validators.required, Validators.maxLength(80)]],
    dni: ['', [Validators.pattern(/^\d{8}$/)]],
  });
  readonly clave = this.fb.nonNullable.group(
    {
      claveActual: ['', [Validators.required]],
      claveNueva: ['', [Validators.required, Validators.minLength(8)]],
      repetir: ['', [Validators.required]],
    },
    { validators: clavesIguales },
  );

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.api.perfil().subscribe({
      next: (p) => {
        this.perfil = p;
        this.datos.setValue({ nombre: p.usuario.nombre, apellido: p.usuario.apellido, dni: '' });
        // Un lector sin DNI debe registrarlo para poder pedir libros.
        const dni = this.datos.controls.dni;
        dni.setValidators(
          !p.usuario.dni && p.usuario.rol === 'LECTOR'
            ? [Validators.required, Validators.pattern(/^\d{8}$/)]
            : [Validators.pattern(/^\d{8}$/)],
        );
        dni.updateValueAndValidity();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo cargar tu perfil.');
        this.cdr.markForCheck();
      },
    });
  }

  guardarDatos(): void {
    if (this.datos.invalid) {
      this.datos.markAllAsTouched();
      return;
    }
    this.guardandoDatos = true;
    this.okDatos = '';
    this.errorDatos = '';
    const v = this.datos.getRawValue();
    const dni = v.dni.trim();
    this.api
      .actualizarPerfil({ nombre: v.nombre.trim(), apellido: v.apellido.trim(), ...(dni ? { dni } : {}) })
      .subscribe({
      next: () => {
        this.guardandoDatos = false;
        this.okDatos = 'Datos actualizados.';
        this.cargar(); // recarga el estado de la cuenta (el DNI puede desbloquear los préstamos)
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.guardandoDatos = false;
        this.errorDatos = mensajeError(e, 'No se pudieron guardar tus datos.');
        this.cdr.markForCheck();
      },
    });
  }

  cambiarClave(): void {
    if (this.clave.invalid) {
      this.clave.markAllAsTouched();
      return;
    }
    this.guardandoClave = true;
    this.okClave = '';
    this.errorClave = '';
    const v = this.clave.getRawValue();
    this.api.cambiarClave({ claveActual: v.claveActual, claveNueva: v.claveNueva }).subscribe({
      next: () => {
        this.guardandoClave = false;
        this.okClave = 'Contraseña actualizada. Úsala la próxima vez que inicies sesión.';
        this.clave.reset();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.guardandoClave = false;
        this.errorClave = mensajeError(e, 'No se pudo cambiar la contraseña.');
        this.cdr.markForCheck();
      },
    });
  }
}
