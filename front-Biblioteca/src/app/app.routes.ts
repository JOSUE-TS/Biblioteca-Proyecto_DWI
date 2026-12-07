import { Routes } from '@angular/router';
import { guardAdmin, guardInvitado, guardSesion } from './guards/guards';
import { LoginComponent } from './componentes/autenticacion/login/login.component';
import { CatalogoLibrosComponent } from './componentes/catalogo/catalogo-libros/catalogo-libros.component';
import { FormularioLibroComponent } from './componentes/libros/formulario-libro/formulario-libro.component';
import { GestionPrestamosComponent } from './componentes/prestamos/gestion-prestamos/gestion-prestamos.component';
import { RegistroComponent } from './componentes/autenticacion/registro/registro.component';
import { GestionCategoriasComponent } from './componentes/categorias/gestion-categorias/gestion-categorias.component';
import { GestionUsuariosComponent } from './componentes/usuarios/gestion-usuarios/gestion-usuarios.component';
import { MisPrestamosComponent } from './componentes/prestamos/mis-prestamos/mis-prestamos.component';
import { ReportesComponent } from './componentes/reportes/reportes.component';
import { PerfilComponent } from './componentes/perfil/perfil.component';
import { GestionLectoresComponent } from './componentes/lectores/gestion-lectores/gestion-lectores.component';
import { GestionAutoresComponent } from './componentes/autores/gestion-autores/gestion-autores.component';
import { GestionEditorialesComponent } from './componentes/editoriales/gestion-editoriales/gestion-editoriales.component';
import { GestionMultasComponent } from './componentes/multas/gestion-multas/gestion-multas.component';

export const routes: Routes = [
  { path: 'login', component: LoginComponent, canActivate: [guardInvitado] },
  { path: 'registro', component: RegistroComponent, canActivate: [guardInvitado] },
  { path: 'catalogo', component: CatalogoLibrosComponent, canActivate: [guardSesion] },
  { path: 'mis-prestamos', component: MisPrestamosComponent, canActivate: [guardSesion] },
  { path: 'perfil', component: PerfilComponent, canActivate: [guardSesion] },
  {
    path: 'libros/nuevo',
    component: FormularioLibroComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'libros/editar/:id',
    component: FormularioLibroComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'prestamos',
    component: GestionPrestamosComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'categorias',
    component: GestionCategoriasComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'autores',
    component: GestionAutoresComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'editoriales',
    component: GestionEditorialesComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'multas',
    component: GestionMultasComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'lectores',
    component: GestionLectoresComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'reportes',
    component: ReportesComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  {
    path: 'usuarios',
    component: GestionUsuariosComponent,
    canActivate: [guardSesion, guardAdmin],
  },
  { path: '', pathMatch: 'full', redirectTo: 'catalogo' },
  { path: '**', redirectTo: 'catalogo' },
];
