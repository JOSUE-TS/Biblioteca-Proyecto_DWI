import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { Autor } from '../../../modelos/modelos';
import { mensajeError } from '../../../servicios/utilidades';
import { PaginadorComponent } from '../../compartidos/paginador.component';

@Component({
  selector: 'app-gestion-autores',
  imports: [ReactiveFormsModule, RouterLink, PaginadorComponent],
  templateUrl: './gestion-autores.component.html',
  styleUrl: '../../categorias/gestion-categorias/gestion-categorias.component.scss',
})
export class GestionAutoresComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  /** Autores de la página actual (búsqueda y paginación en el servidor). */
  autores: Autor[] = [];
  busqueda = '';
  pagina = 0;
  readonly tamano = 10;
  total = 0;
  totalPaginas = 0;
  private temporizador?: ReturnType<typeof setTimeout>;
  editando?: number;
  cargando = true;
  guardando = false;
  error = '';
  mensaje = '';
  readonly form = this.fb.nonNullable.group({
    nombre: ['', [Validators.required, Validators.maxLength(150)]],
  });

  ngOnInit(): void {
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.api.autoresPagina({ q: this.busqueda, pagina: this.pagina, tamano: this.tamano }).subscribe({
      next: (p) => {
        this.autores = p.contenido;
        this.total = p.total;
        this.totalPaginas = p.totalPaginas;
        this.pagina = p.pagina;
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar los autores.');
        this.cargando = false;
        this.cdr.markForCheck();
      },
    });
  }

  buscar(texto: string): void {
    this.busqueda = texto;
    clearTimeout(this.temporizador);
    this.temporizador = setTimeout(() => {
      this.pagina = 0;
      this.cargar();
    }, 300);
  }

  irAPagina(p: number): void {
    this.pagina = p;
    this.cargar();
  }

  editar(autor: Autor): void {
    this.editando = autor.id;
    this.mensaje = '';
    this.error = '';
    this.form.setValue({ nombre: autor.nombre });
  }

  cancelarEdicion(): void {
    this.editando = undefined;
    this.form.reset();
    this.error = '';
  }

  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.guardando = true;
    this.error = '';
    this.mensaje = '';
    const eraEdicion = !!this.editando;
    this.api.guardarAutor({ nombre: this.form.getRawValue().nombre.trim() }, this.editando).subscribe({
      next: () => {
        this.guardando = false;
        this.mensaje = eraEdicion ? 'Autor actualizado.' : 'Autor creado.';
        this.cancelarEdicion();
        this.cargar();
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.guardando = false;
        this.error = mensajeError(e, 'No se pudo guardar el autor.');
        this.cdr.markForCheck();
      },
    });
  }

  borrar(autor: Autor): void {
    if (!confirm(`¿Eliminar al autor “${autor.nombre}”?`)) return;
    this.error = '';
    this.mensaje = '';
    this.api.borrarAutor(autor.id).subscribe({
      next: () => {
        this.mensaje = 'Autor eliminado.';
        if (this.editando === autor.id) this.cancelarEdicion();
        if (this.autores.length === 1 && this.pagina > 0) this.pagina--;
        this.cargar();
      },
      error: (e) => {
        // 409 si todavía figura en algún libro (el mensaje del back-end dice en cuántos).
        this.error = mensajeError(e, 'No se pudo eliminar el autor.');
        this.cdr.markForCheck();
      },
    });
  }
}
