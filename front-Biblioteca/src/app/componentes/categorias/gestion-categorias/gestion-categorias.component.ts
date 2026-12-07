import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { Categoria } from '../../../modelos/modelos';
import { mensajeError } from '../../../servicios/utilidades';
import { PaginadorComponent } from '../../compartidos/paginador.component';

@Component({
  selector: 'app-gestion-categorias',
  imports: [ReactiveFormsModule, RouterLink, PaginadorComponent],
  templateUrl: './gestion-categorias.component.html',
  styleUrl: './gestion-categorias.component.scss',
})
export class GestionCategoriasComponent implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  private readonly fb = inject(FormBuilder);
  private readonly cdr = inject(ChangeDetectorRef);
  /** Categorías de la página actual (búsqueda y paginación en el servidor). */
  categorias: Categoria[] = [];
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
    nombre: ['', [Validators.required, Validators.maxLength(80)]],
    descripcion: ['', [Validators.maxLength(240)]],
  });

  ngOnInit(): void {
    this.cargar();
  }

  ngOnDestroy(): void {
    clearTimeout(this.temporizador);
  }

  cargar(): void {
    this.cargando = true;
    this.api.categoriasPagina({ q: this.busqueda, pagina: this.pagina, tamano: this.tamano }).subscribe({
      next: (p) => {
        this.categorias = p.contenido;
        this.total = p.total;
        this.totalPaginas = p.totalPaginas;
        this.pagina = p.pagina;
        this.cargando = false;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar las categorías.');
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

  editar(categoria: Categoria): void {
    this.editando = categoria.id;
    this.mensaje = '';
    this.error = '';
    this.form.setValue({
      nombre: categoria.nombre,
      descripcion: categoria.descripcion ?? '',
    });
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
    const datos = this.form.getRawValue();
    this.api
      .guardarCategoria(
        { nombre: datos.nombre.trim(), descripcion: datos.descripcion.trim() || undefined },
        this.editando,
      )
      .subscribe({
        next: () => {
          this.guardando = false;
          this.mensaje = this.editando ? 'Categoría actualizada.' : 'Categoría creada.';
          this.cancelarEdicion();
          this.cargar();
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.guardando = false;
          this.error =
            e.status === 409
              ? 'Ya existe una categoría con ese nombre.'
              : mensajeError(e, 'No se pudo guardar la categoría. Revisa los datos e inténtalo de nuevo.');
          this.cdr.markForCheck();
        },
      });
  }

  borrar(categoria: Categoria): void {
    if (!confirm(`¿Eliminar la categoría “${categoria.nombre}”?`)) return;
    this.error = '';
    this.mensaje = '';
    this.api.borrarCategoria(categoria.id).subscribe({
      next: () => {
        this.mensaje = 'Categoría eliminada.';
        if (this.editando === categoria.id) this.cancelarEdicion();
        if (this.categorias.length === 1 && this.pagina > 0) this.pagina--;
        this.cargar();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudo eliminar la categoría.');
        this.cdr.markForCheck();
      },
    });
  }
}
