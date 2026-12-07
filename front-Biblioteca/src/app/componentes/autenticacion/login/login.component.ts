import { ChangeDetectorRef, Component, inject } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { AuthService } from '../../../servicios/auth.service';
import { mensajeError } from '../../../servicios/utilidades';

@Component({
  selector: 'app-login',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent {
  private fb = inject(FormBuilder);
  private auth = inject(AuthService);
  private router = inject(Router);
  private route = inject(ActivatedRoute);
  private readonly cdr = inject(ChangeDetectorRef);
  form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email]],
    // Solo obligatoria: la longitud mínima (8) se exige al crear o cambiar la contraseña, no al entrar.
    // Si el login pidiera otra longitud, bloquearía en el navegador cuentas válidas o daría pistas sobre la regla.
    clave: ['', [Validators.required]],
  });
  cargando = false;
  error = '';
  readonly registrado = this.route.snapshot.queryParamMap.get('registrado') === '1';
  readonly expirado = this.route.snapshot.queryParamMap.get('expirado') === '1';
  entrar(): void {
    this.error = '';
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.cargando = true;
    this.auth.login(this.form.getRawValue()).subscribe({
      next: () => {
        this.cargando = false;
        void this.router.navigateByUrl(
          this.route.snapshot.queryParamMap.get('returnUrl') || '/catalogo',
        );
      },
      error: (e) => {
        this.cargando = false;
        this.error =
          e.status === 401
            ? 'Correo o contraseña incorrectos.'
            : mensajeError(e, 'No se pudo iniciar sesión. Inténtalo de nuevo.');
        this.cdr.markForCheck();
      },
    });
  }
}
