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
      // Solo la primera respuesta 401 actúa: logout() deja auth.token() en null, así que las demás
      // (peticiones que estaban en curso con el mismo token) no repiten el cierre ni la navegación.
      // Tampoco se cierra una sesión más nueva si responde tarde una petición hecha con un token anterior.
      if (e.status === 401 && token && !esAcceso && auth.token() === token) {
        auth.logout();
        const enLogin = router.url.split(/[?#]/)[0] === '/login';
        void router.navigate(['/login'], {
          queryParams: enLogin ? { expirado: '1' } : { expirado: '1', returnUrl: router.url },
        });
      }
      return throwError(() => e);
    }),
  );
};
