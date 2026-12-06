import { Component, OnInit, inject, signal } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { ApiService } from '../../servicios/api.service';
import { AuthService } from '../../servicios/auth.service';
import { Multa, PrestamoActividad, Reserva, ResumenBiblioteca } from '../../modelos/modelos';

type Modulo = 'multas-pagos' | 'reservas' | 'mis-reservas' | 'usuarios' | 'reportes' | 'autores' | 'editoriales';
@Component({ selector: 'app-administracion', imports: [FormsModule, DecimalPipe, RouterLink], templateUrl: './administracion.component.html', styleUrl: './administracion.component.scss' })
export class AdministracionComponent implements OnInit {
  readonly meses = [
    { valor: '01', nombre: 'Enero' }, { valor: '02', nombre: 'Febrero' },
    { valor: '03', nombre: 'Marzo' }, { valor: '04', nombre: 'Abril' },
    { valor: '05', nombre: 'Mayo' }, { valor: '06', nombre: 'Junio' },
    { valor: '07', nombre: 'Julio' }, { valor: '08', nombre: 'Agosto' },
    { valor: '09', nombre: 'Septiembre' }, { valor: '10', nombre: 'Octubre' },
    { valor: '11', nombre: 'Noviembre' }, { valor: '12', nombre: 'Diciembre' },
  ];
  private readonly api = inject(ApiService);
  private readonly route = inject(ActivatedRoute);
  readonly auth = inject(AuthService);
  modulo: Modulo = 'reportes';
  readonly multas = signal<Multa[]>([]);
  readonly reservas = signal<Reserva[]>([]);
  readonly filtroReservaMes = signal('');
  readonly filtroReservaAnio = signal('');
  readonly filtroReservaEstado = signal('');
  readonly resumen = signal<ResumenBiblioteca | null>(null);
  readonly actividad = signal<PrestamoActividad[]>([]);
  readonly registros = signal<{nombre: string; libros: number}[]>([]);
  readonly usuarios = signal<{id: number; nombre: string; apellido: string; email: string; codigo: string; rol: string}[]>([]);
  readonly cargando = signal(false); readonly error = signal(''); readonly aviso = signal('');
  readonly busqueda = signal(''); readonly editando = signal('');
  nuevoNombre = '';
  usuario: {nombre: string; apellido: string; email: string; clave: string; rol: 'ADMIN' | 'LECTOR'} = {nombre: '', apellido: '', email: '', clave: '', rol: 'LECTOR'};
  ngOnInit() { this.route.url.subscribe(() => { this.modulo = (this.route.snapshot.data['modulo'] as Modulo) || 'reportes'; this.cargar(); }); }
  get titulo() { return ({'multas-pagos': 'Multas y pagos', reservas: 'Reservas', 'mis-reservas': 'Mis reservas', usuarios: 'Usuarios', reportes: 'Reportes', autores: 'Autores', editoriales: 'Editoriales'})[this.modulo]; }
  get filtrados() { const q = this.busqueda().toLocaleLowerCase(); return this.registros().filter(x => x.nombre.toLocaleLowerCase().includes(q)); }
  get aniosReserva() { return [...new Set(this.reservas().map(r => r.fechaSolicitud.slice(0, 4)))].sort((a, b) => b.localeCompare(a)); }
  get reservasFiltradas() { return this.reservas().filter(r => (!this.filtroReservaMes() || r.fechaSolicitud.slice(5, 7) === this.filtroReservaMes()) && (!this.filtroReservaAnio() || r.fechaSolicitud.slice(0, 4) === this.filtroReservaAnio()) && (!this.filtroReservaEstado() || r.estado === this.filtroReservaEstado())); }
  cargar() {
    this.error.set(''); this.aviso.set(''); this.cargando.set(true);
    const done = () => this.cargando.set(false);
    if (this.modulo === 'multas-pagos') this.api.multas().subscribe({next: x => {this.multas.set(x); done();}, error: () => {this.error.set('No se pudieron cargar multas y pagos.'); done();}});
    else if (this.modulo === 'reservas') this.api.reservas().subscribe({next: x => {this.reservas.set(x); done();}, error: () => {this.error.set('No se pudieron cargar las reservas.'); done();}});
    else if (this.modulo === 'mis-reservas') this.api.misReservas().subscribe({next: x => {this.reservas.set(x); done();}, error: () => {this.error.set('No se pudieron cargar tus reservas.'); done();}});
    else if (this.modulo === 'reportes') { this.api.resumenBiblioteca().subscribe({next: x => this.resumen.set(x), error: () => this.error.set('No se pudo cargar el resumen.')}); this.api.actividadPrestamos().subscribe({next: x => {this.actividad.set(x); done();}, error: () => {this.error.set('No se pudo cargar la actividad.'); done();}}); }
    else if (this.modulo === 'usuarios') this.api.usuarios().subscribe({next: x => {this.usuarios.set(x); done();}, error: () => {this.error.set('No se pudieron cargar los usuarios.'); done();}});
    else { const peticion = this.modulo === 'autores' ? this.api.autores() : this.api.editoriales(); peticion.subscribe({next: x => {this.registros.set(x); done();}, error: () => {this.error.set('No se pudo cargar el catálogo.'); done();}}); }
  }
  pagar(m: Multa) { if (!window.confirm(`¿Confirmas el pago de S/ ${Number(m.monto).toFixed(2)} de la multa #${m.id}?`)) return; this.api.pagarMulta(m.id).subscribe({next: () => {this.aviso.set('Pago registrado correctamente.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se pudo registrar el pago.')}); }
  actualizarReserva(r: Reserva, estado: Reserva['estado']) { const accion = estado === 'ATENDIDA' ? 'crear el préstamo de 15 días desde' : 'cancelar'; if (!window.confirm(`¿Confirmas ${accion} la reserva #${r.id} de “${r.libro.titulo}”?`)) return; this.api.cambiarEstadoReserva(r.id, estado).subscribe({next: () => {this.aviso.set(estado === 'ATENDIDA' ? 'Reserva atendida correctamente.' : 'Reserva cancelada correctamente.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se pudo actualizar la reserva.')}); }
  renombrar(nombre: string) { const nuevo = this.nuevoNombre.trim(); if (!nuevo) {this.error.set('Escribe el nuevo nombre antes de guardar.'); return;} if (!window.confirm(`¿Cambiar “${nombre}” por “${nuevo}” en los libros asociados?`)) return; const req = this.modulo === 'autores' ? this.api.renombrarAutor(nombre, nuevo) : this.api.renombrarEditorial(nombre, nuevo); req.subscribe({next: () => {this.editando.set(''); this.nuevoNombre = ''; this.aviso.set('Cambios guardados correctamente.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se pudo actualizar el registro.')}); }
  eliminar(nombre: string) { if (!window.confirm(`¿Eliminar «${nombre}» del catálogo? No se permite mientras tenga libros asociados.`)) return; const req = this.modulo === 'autores' ? this.api.eliminarAutor(nombre) : this.api.eliminarEditorial(nombre); req.subscribe({next: () => {this.aviso.set('Registro eliminado.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se puede eliminar porque tiene libros asociados.')}); }
  crearUsuario() { if (!this.usuario.nombre.trim() || !this.usuario.apellido.trim() || !this.usuario.email.trim() || this.usuario.clave.length < 8) {this.error.set('Completa los campos. La contraseña debe tener al menos 8 caracteres.'); return;} if (!window.confirm(`¿Confirmas crear la cuenta de ${this.usuario.nombre} ${this.usuario.apellido} con rol ${this.usuario.rol}?`)) return; this.api.crearUsuario(this.usuario).subscribe({next: () => {this.usuario = {nombre:'',apellido:'',email:'',clave:'',rol:'LECTOR'}; this.aviso.set('Usuario creado correctamente.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se pudo crear el usuario.')}); }
  borrarUsuario(u: {id:number; email:string; rol:string}) { if (u.rol === 'ADMIN') { window.alert('No se puede eliminar a un administrador.'); return; } if (!window.confirm(`¿Eliminar a ${u.email}? No se puede eliminar a usuarios con préstamos pendientes o registros asociados.`)) return; this.api.borrarUsuario(u.id).subscribe({next: () => {this.aviso.set('Usuario eliminado correctamente.'); this.cargar();}, error: e => this.error.set(e.error?.detail || e.error?.message || 'No se pudo eliminar el usuario.')}); }
  hoy() { const d = new Date(); d.setMinutes(d.getMinutes() - d.getTimezoneOffset()); return d.toISOString().slice(0, 10); }
}
