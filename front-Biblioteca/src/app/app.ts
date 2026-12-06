import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './servicios/auth.service';

@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
  templateUrl: './app.html',
  styleUrl: './app.scss',
})
export class App {
  readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  get breadcrumb(): string {
    if (this.router.url.startsWith('/multas-pagos')) return 'CIRCULACIÓN / MULTAS Y PAGOS';
    if (this.router.url.startsWith('/reservas')) return 'CIRCULACIÓN / RESERVAS';
    if (this.router.url.startsWith('/usuarios')) return 'ADMINISTRACIÓN / USUARIOS';
    if (this.router.url.startsWith('/reportes')) return 'ADMINISTRACIÓN / REPORTES';
    if (this.router.url.startsWith('/autores')) return 'CATÁLOGO / AUTORES';
    if (this.router.url.startsWith('/editoriales')) return 'CATÁLOGO / EDITORIALES';
    if (this.router.url.startsWith('/prestamos')) return 'CIRCULACIÓN / PRÉSTAMOS';
    if (this.router.url.startsWith('/mis-prestamos')) return 'MI ACTIVIDAD / PRÉSTAMOS';
    if (this.router.url.startsWith('/mis-reservas')) return 'MI ACTIVIDAD / RESERVAS';
    if (this.router.url.startsWith('/categorias')) return 'COLECCIÓN / CATEGORÍAS';
    if (this.router.url.startsWith('/libros/editar')) return 'COLECCIÓN / EDICIÓN';
    if (this.router.url.startsWith('/libros/nuevo')) return 'COLECCIÓN / REGISTRO';
    return '01 / PORTADA';
  }
  get cabecera(): string {
    return this.router.url.startsWith('/prestamos') || this.router.url.startsWith('/mis-prestamos') || this.router.url.startsWith('/mis-reservas')
      ? 'SISTEMA DE CIRCULACIÓN'
      : 'CATÁLOGO DE COLECCIÓN';
  }
  salir(): void {
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }
}
