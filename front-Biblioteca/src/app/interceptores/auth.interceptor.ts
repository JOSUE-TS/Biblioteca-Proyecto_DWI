import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { catchError, throwError } from 'rxjs';
import { AuthService } from '../servicios/auth.service';
import { environment } from '../../environments/environment';

export const authInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  const token =
    typeof sessionStorage === 'undefined' ? null : sessionStorage.getItem('biblioteca_token');
  const esAcceso = req.url.endsWith('/auth/login') || req.url.endsWith('/auth/registro');
  const peticion =
    // Solo se envía el token a nuestra API, nunca a otros dominios.
    token && req.url.startsWith(`${environment.apiUrl}/`) && !esAcceso
      ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } })
      : req;
  return next(peticion).pipe(
    catchError((e: HttpErrorResponse) => {
      // Token vencido o inválido: se cierra la sesión y se vuelve al login.
      if (e.status === 401 && token && !esAcceso) {
        auth.logout();
        void router.navigate(['/login'], {
          queryParams: { expirado: '1', returnUrl: router.url },
        });
      }
      return throwError(() => e);
    }),
  );
};
