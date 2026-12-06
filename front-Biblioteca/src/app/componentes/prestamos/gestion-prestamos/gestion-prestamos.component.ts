import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import { FormBuilder, FormsModule, ReactiveFormsModule, Validators } from '@angular/forms';
import { ApiService } from '../../../servicios/api.service';
import { Libro, Prestamo, Usuario } from '../../../modelos/modelos';

@Component({
  selector: 'app-gestion-prestamos',
  imports: [ReactiveFormsModule, FormsModule],
  templateUrl: './gestion-prestamos.component.html',
  styleUrl: './gestion-prestamos.component.scss',
})
export class GestionPrestamosComponent implements OnInit {
  readonly meses = [
    { valor: '01', nombre: 'Enero' }, { valor: '02', nombre: 'Febrero' },
    { valor: '03', nombre: 'Marzo' }, { valor: '04', nombre: 'Abril' },
    { valor: '05', nombre: 'Mayo' }, { valor: '06', nombre: 'Junio' },
    { valor: '07', nombre: 'Julio' }, { valor: '08', nombre: 'Agosto' },
    { valor: '09', nombre: 'Septiembre' }, { valor: '10', nombre: 'Octubre' },
    { valor: '11', nombre: 'Noviembre' }, { valor: '12', nombre: 'Diciembre' },
  ];
  private api = inject(ApiService);
  private fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  prestamos: Prestamo[] = [];
  usuarios: Usuario[] = [];
  libros: Libro[] = [];
  filtroLibro = '';
  filtroUsuario = '';
  filtroMes = '';
  filtroAnio = '';
  filtroEstado = '';
  cargando = true;
  error = '';
  ok = '';
  modal = false;
  form = this.fb.nonNullable.group({
    libroId: ['', [Validators.required]],
    usuarioId: ['', [Validators.required]],
    fechaPrestamo: [this.fechaActual(), [Validators.required]],
    observacion: [''],
  });
  readonly hoy = (() => {
    const d = new Date();
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 10);
  })();
  readonly maxFecha = (() => {
    const d = new Date();
    d.setDate(d.getDate() + 15);
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 10);
  })();
  get fechaEstimadaAutomatica(): string {
    const [year, month, day] = this.form.controls.fechaPrestamo.value.split('-').map(Number);
    if (!year || !month || !day) return '';
    return new Date(Date.UTC(year, month - 1, day + 15)).toISOString().slice(0, 10);
  }
  private fechaActual(): string {
    const d = new Date();
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 10);
  }
  ngOnInit(): void {
    this.cargar();
    this.api.usuarios().subscribe({
      next: (d) => {
        this.usuarios = d.filter((u) => u.rol === 'LECTOR');
        this.cdr.markForCheck();
      },
      error: () => {
        this.error = 'No se pudieron cargar usuarios.';
        this.cdr.markForCheck();
      },
    });
    this.api.libros().subscribe({
      next: (d) => {
        this.libros = d.filter((l) => l.ejemplaresDisponibles > 0);
        this.cdr.markForCheck();
      },
      error: () => {
        this.error = 'No se pudieron cargar los libros disponibles.';
        this.cdr.markForCheck();
      },
    });
  }
  cargar(): void {
    this.cargando = true;
    this.api.prestamos().subscribe({
      next: (d) => {
        this.prestamos = d.sort((a, b) => b.id - a.id);
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: () => {
        this.error = 'No se pudieron cargar los préstamos.';
        this.cargando = false;
        this.cdr.markForCheck();
      },
    });
  }
  get activos(): number {
    return this.prestamos.filter((p) => !p.fechaDevolucion).length;
  }
  get aniosPrestamo(): string[] {
    return [...new Set(this.prestamos.map((p) => p.fechaPrestamo.slice(0, 4)))].sort((a, b) => b.localeCompare(a));
  }
  get prestamosFiltrados(): Prestamo[] {
    return this.prestamos.filter((p) => {
      const estado = this.estadoPrestamo(p);
      return (!this.filtroMes || p.fechaPrestamo.slice(5, 7) === this.filtroMes)
        && (!this.filtroAnio || p.fechaPrestamo.slice(0, 4) === this.filtroAnio)
        && (!this.filtroEstado || estado === this.filtroEstado);
    });
  }
  estadoPrestamo(p: Prestamo): 'ACTIVO' | 'VENCIDO' | 'DEVUELTO' {
    if (p.fechaDevolucion) return 'DEVUELTO';
    return p.fechaEstimada < this.hoy ? 'VENCIDO' : 'ACTIVO';
  }
  get librosFiltrados(): Libro[] {
    const q = this.filtroLibro.trim().toLocaleLowerCase();
    return this.libros.filter((l) => `${l.titulo} ${l.autor} ${l.isbn ?? ''}`.toLocaleLowerCase().includes(q));
  }
  get usuariosFiltrados(): Usuario[] {
    const q = this.filtroUsuario.trim().toLocaleLowerCase();
    return this.usuarios.filter((u) => `${u.nombre} ${u.apellido} ${u.codigo} ${u.email}`.toLocaleLowerCase().includes(q));
  }
  registrar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    if (!window.confirm(`¿Confirmas prestar el libro el ${v.fechaPrestamo}? La devolución quedará para el ${this.fechaEstimadaAutomatica} (15 días después).`)) return;
    this.api
      .crearPrestamo({
        libroId: Number(v.libroId),
        usuarioId: Number(v.usuarioId),
        fechaPrestamo: v.fechaPrestamo,
        observacion: v.observacion,
      })
      .subscribe({
        next: () => {
          this.modal = false;
          this.form.reset();
          this.ok = 'Préstamo registrado correctamente.';
          this.cdr.markForCheck();
          this.cargar();
        },
        error: (e) => {
          this.error =
            e.error?.detail || 'No se pudo registrar el préstamo.';
          this.cdr.markForCheck();
        },
      });
  }
  devolver(p: Prestamo): void {
    if (!confirm(`¿Registrar la devolución de “${p.libro.titulo}”?`)) return;
    this.api.devolver(p.id).subscribe({
      next: () => {
        this.ok = 'Devolución registrada.';
        this.cdr.markForCheck();
        this.cargar();
      },
      error: (e) => {
        this.error = e.error?.detail || 'No se pudo registrar la devolución.';
        this.cdr.markForCheck();
      },
    });
  }
}
