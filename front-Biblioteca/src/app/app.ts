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
  /** /login y /registro se muestran siempre sin el menú lateral. */
  get enPaginaPublica(): boolean {
    const ruta = this.router.url.split(/[?#]/)[0];
    return ruta === '/login' || ruta === '/registro';
  }
  get breadcrumb(): string {
    if (this.router.url.startsWith('/prestamos')) return 'CIRCULACIÓN / PRÉSTAMOS';
    if (this.router.url.startsWith('/mis-prestamos')) return 'MI ACTIVIDAD / PRÉSTAMOS';
    if (this.router.url.startsWith('/lectores')) return 'CIRCULACIÓN / LECTORES';
    if (this.router.url.startsWith('/multas')) return 'CIRCULACIÓN / MULTAS';
    if (this.router.url.startsWith('/usuarios')) return 'ADMINISTRACIÓN / USUARIOS';
    if (this.router.url.startsWith('/reportes')) return 'ADMINISTRACIÓN / REPORTES';
    if (this.router.url.startsWith('/perfil')) return 'MI CUENTA / PERFIL';
    if (this.router.url.startsWith('/categorias')) return 'COLECCIÓN / CATEGORÍAS';
    if (this.router.url.startsWith('/autores')) return 'COLECCIÓN / AUTORES';
    if (this.router.url.startsWith('/editoriales')) return 'COLECCIÓN / EDITORIALES';
    if (this.router.url.startsWith('/libros/editar')) return 'COLECCIÓN / EDICIÓN';
    if (this.router.url.startsWith('/libros/nuevo')) return 'COLECCIÓN / REGISTRO';
    return '01 / PORTADA';
  }
  get cabecera(): string {
    if (this.router.url.startsWith('/usuarios') || this.router.url.startsWith('/reportes'))
      return 'ADMINISTRACIÓN';
    if (this.router.url.startsWith('/perfil')) return 'MI CUENTA';
    return this.router.url.startsWith('/prestamos') ||
      this.router.url.startsWith('/mis-prestamos') ||
      this.router.url.startsWith('/lectores') ||
      this.router.url.startsWith('/multas')
      ? 'SISTEMA DE CIRCULACIÓN'
      : 'CATÁLOGO DE COLECCIÓN';
  }
  salir(): void {
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }
}
