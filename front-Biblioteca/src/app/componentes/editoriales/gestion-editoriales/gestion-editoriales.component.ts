import { ChangeDetectorRef, Component, inject, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { Editorial } from '../../../modelos/modelos';
import { mensajeError } from '../../../servicios/utilidades';

/** Editoriales que figuran en los libros: cuántos libros tiene cada una y cambio de nombre en bloque. */
@Component({
  selector: 'app-gestion-editoriales',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './gestion-editoriales.component.html',
  styleUrl: '../../categorias/gestion-categorias/gestion-categorias.component.scss',
})
export class GestionEditorialesComponent implements OnInit {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);

  editoriales: Editorial[] = [];
  busqueda = '';
  /** Editorial que se está renombrando. */
  editando: Editorial | null = null;
  cargando = true;
  guardando = false;
  error = '';
  mensaje = '';
  readonly form = this.fb.nonNullable.group({
    nombre: ['', [Validators.required, Validators.maxLength(255)]],
  });

  /** La lista es corta (una fila por editorial): se filtra en el navegador. */
  get filtradas(): Editorial[] {
    const q = this.busqueda.trim().toLocaleLowerCase();
    return q ? this.editoriales.filter((e) => e.nombre.toLocaleLowerCase().includes(q)) : this.editoriales;
  }

  ngOnInit(): void {
    this.cargar();
  }

  cargar(): void {
    this.cargando = true;
    this.api.editoriales().subscribe({
      next: (lista) => {
        this.editoriales = lista;
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar las editoriales.');
        this.cargando = false;
        this.cdr.markForCheck();
      },
    });
  }

  editar(e: Editorial): void {
    this.editando = e;
    this.mensaje = '';
    this.error = '';
    this.form.setValue({ nombre: e.nombre });
  }

  cancelarEdicion(): void {
    this.editando = null;
    this.form.reset({ nombre: '' });
  }

  guardar(): void {
    if (!this.editando) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    const nuevo = this.form.controls.nombre.value.trim();
    if (nuevo === this.editando.nombre) {
      this.cancelarEdicion();
      return;
    }
    this.guardando = true;
    this.error = '';
    this.api.renombrarEditorial(this.editando.nombre, nuevo).subscribe({
      next: (r) => {
        this.mensaje = `Editorial renombrada en ${r.librosActualizados} ${r.librosActualizados === 1 ? 'libro' : 'libros'}.`;
        this.guardando = false;
        this.cancelarEdicion();
        this.cargar();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo renombrar la editorial.');
        this.guardando = false;
        this.cdr.markForCheck();
      },
    });
  }
}
