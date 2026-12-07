import { ChangeDetectorRef, Component, inject, OnDestroy, OnInit } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { ApiService } from '../../../servicios/api.service';
import { Autor, Categoria } from '../../../modelos/modelos';
import { of, switchMap, tap } from 'rxjs';

import { mensajeError } from '../../../servicios/utilidades';

/** Mismo criterio que el back-end: ISBN-10 (9 dígitos + dígito o X) o ISBN-13, con guiones o espacios opcionales. */
export function isbnValido(control: AbstractControl<string>): ValidationErrors | null {
  const valor = (control.value ?? '').trim();
  if (!valor) return null;
  if (!/^[0-9Xx -]+$/.test(valor)) return { isbn: true };
  const digitos = valor.replace(/[- ]/g, '');
  return /^\d{9}[\dXx]$/.test(digitos) || /^\d{13}$/.test(digitos) ? null : { isbn: true };
}

/** Un libro necesita al menos un autor. */
export function alMenosUnAutor(control: AbstractControl<Autor[]>): ValidationErrors | null {
  return control.value?.length ? null : { sinAutores: true };
}

@Component({
  selector: 'app-formulario-libro',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './formulario-libro.component.html',
  styleUrl: './formulario-libro.component.scss',
})
export class FormularioLibroComponent implements OnInit, OnDestroy {
  private fb = inject(FormBuilder);
  private api = inject(ApiService);
  private readonly cdr = inject(ChangeDetectorRef);
  private route = inject(ActivatedRoute);
  private router = inject(Router);
  categorias: Categoria[] = [];
  /** Autores registrados, para elegir en el formulario. */
  autoresDisponibles: Autor[] = [];
  /** Texto escrito en el buscador de autores. */
  textoAutor = '';
  agregandoAutor = false;
  errorAutor = '';
  id?: number;
  /** Año mínimo (imprenta) y año actual calculado, no fijo. */
  readonly anioMinimo = 1450;
  readonly anioActual = new Date().getFullYear();
  /** Ejemplares prestados o apartados del libro en edición: el total no puede bajar de aquí. */
  ocupados = 0;
  minimoEjemplares = 1;
  cargando = false;
  error = '';
  errorPortada = '';
  archivoPortada: File | null = null;
  vistaPreviaPortada: string | null = null;
  /** URL de la portada guardada en la base (null si el libro no tiene). */
  portadaActual: string | null = null;
  /** El administrador pidió quitar la portada actual; se aplica al guardar. */
  quitarPortada = false;
  form = this.fb.nonNullable.group({
    titulo: ['', [Validators.required, Validators.maxLength(160)]],
    autores: [[] as Autor[], [alMenosUnAutor]],
    editorial: [''],
    isbn: ['', [isbnValido]],
    anioPublicacion: ['', [Validators.min(1450), Validators.max(new Date().getFullYear())]],
    ejemplaresTotales: [1, [Validators.required, Validators.min(1), Validators.max(9999)]],
    categoriaId: [''],
  });
  ngOnInit(): void {
    this.api.categorias().subscribe({
      next: (d) => {
        this.categorias = d;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar las categorías.');
        this.cdr.markForCheck();
      },
    });
    this.api.autores().subscribe({
      next: (a) => {
        this.autoresDisponibles = a;
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.error = mensajeError(e, 'No se pudieron cargar los autores.');
        this.cdr.markForCheck();
      },
    });
    const value = this.route.snapshot.paramMap.get('id');
    if (value) {
      this.id = Number(value);
      // Solo se pide el libro que se edita (antes se descargaba el catálogo completo).
      this.api.libro(this.id).subscribe({
        next: (b) => {
          this.form.patchValue({
            titulo: b.titulo,
            autores: [...(b.autores ?? [])],
            editorial: b.editorial || '',
            isbn: b.isbn || '',
            anioPublicacion: b.anioPublicacion?.toString() || '',
            ejemplaresTotales: b.ejemplaresTotales || 1,
            categoriaId: b.categoria?.id.toString() || '',
          });
          this.ocupados = Math.max(0, (b.ejemplaresTotales ?? 0) - (b.ejemplaresDisponibles ?? 0));
          this.minimoEjemplares = Math.max(1, this.ocupados);
          const ejemplares = this.form.controls.ejemplaresTotales;
          ejemplares.setValidators([Validators.required, Validators.min(this.minimoEjemplares), Validators.max(9999)]);
          ejemplares.updateValueAndValidity();
          this.portadaActual = this.api.urlPortada(b);
          this.cdr.markForCheck();
        },
        error: (e) => {
          this.error = mensajeError(e, 'No se pudo cargar el libro.');
          this.cdr.markForCheck();
        },
      });
    }
  }
  guardar(): void {
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.cargando = true;
    const v = this.form.getRawValue();
    const libro = {
      titulo: v.titulo.trim(),
      autores: v.autores.map((a) => ({ id: a.id })),
      editorial: v.editorial.trim() || undefined,
      isbn: v.isbn.trim() || undefined,
      anioPublicacion: v.anioPublicacion ? Number(v.anioPublicacion) : undefined,
      ejemplaresTotales: Number(v.ejemplaresTotales),
      categoria: v.categoriaId ? { id: Number(v.categoriaId) } : null,
    };
    let libroGuardado = false;
    this.api
      .guardarLibro(libro, this.id)
      .pipe(
        tap(() => (libroGuardado = true)),
        switchMap((guardado) =>
          this.archivoPortada
            ? this.api.subirPortada(guardado.id, this.archivoPortada)
            : this.quitarPortada && this.portadaActual
              ? this.api.quitarPortada(guardado.id)
              : of(guardado),
        ),
      )
      .subscribe({
        next: () => void this.router.navigateByUrl('/catalogo'),
        error: (e) => {
          this.cargando = false;
          this.error = libroGuardado
            ? `El libro se guardó, pero no se pudo actualizar la portada: ${mensajeError(e, 'error desconocido.')} Inténtalo de nuevo editando el libro.`
            : e.status === 409
              ? 'Ese ISBN ya está registrado.'
              : mensajeError(e, 'No se pudo guardar. Revisa los datos e inténtalo de nuevo.');
          this.cdr.markForCheck();
        },
      });
  }

  /** Autores registrados que coinciden con lo escrito y que aún no están en el libro. */
  get sugerenciasAutor(): Autor[] {
    const texto = this.textoAutor.trim().toLowerCase();
    const elegidos = new Set(this.form.controls.autores.value.map((a) => a.id));
    return this.autoresDisponibles
      .filter((a) => !elegidos.has(a.id) && (!texto || a.nombre.toLowerCase().includes(texto)))
      .slice(0, 8);
  }

  /** ¿Lo escrito no coincide exactamente con ningún autor registrado? (se ofrece crearlo). */
  get autorEsNuevo(): boolean {
    const texto = this.textoAutor.trim().replace(/\s+/g, ' ').toLowerCase();
    return !!texto && !this.autoresDisponibles.some((a) => a.nombre.toLowerCase() === texto);
  }

  elegirAutor(autor: Autor): void {
    const control = this.form.controls.autores;
    if (!control.value.some((a) => a.id === autor.id)) control.setValue([...control.value, autor]);
    control.markAsTouched();
    this.textoAutor = '';
    this.errorAutor = '';
  }

  quitarAutor(autor: Autor): void {
    const control = this.form.controls.autores;
    control.setValue(control.value.filter((a) => a.id !== autor.id));
    control.markAsTouched();
  }

  /** Enter en el buscador: elige el autor que coincide o, si no existe, lo registra y lo agrega. */
  agregarAutorEscrito(event?: Event): void {
    event?.preventDefault();
    const nombre = this.textoAutor.trim().replace(/\s+/g, ' ');
    if (!nombre || this.agregandoAutor) return;
    const existente = this.autoresDisponibles.find((a) => a.nombre.toLowerCase() === nombre.toLowerCase());
    if (existente) {
      this.elegirAutor(existente);
      return;
    }
    this.agregandoAutor = true;
    this.errorAutor = '';
    this.api.guardarAutor({ nombre }).subscribe({
      next: (nuevo) => {
        this.agregandoAutor = false;
        this.autoresDisponibles = [...this.autoresDisponibles, nuevo].sort((a, b) =>
          a.nombre.localeCompare(b.nombre),
        );
        this.elegirAutor(nuevo);
        this.cdr.markForCheck();
      },
      error: (e) => {
        this.agregandoAutor = false;
        this.errorAutor = mensajeError(e, 'No se pudo registrar el autor.');
        this.cdr.markForCheck();
      },
    });
  }

  seleccionarPortada(event: Event): void {
    const input = event.target as HTMLInputElement;
    const archivo = input.files?.[0];
    if (!archivo) return;
    if (!['image/jpeg', 'image/png', 'image/webp'].includes(archivo.type)) {
      this.errorPortada = 'Elige una imagen JPG, PNG o WEBP.';
      input.value = '';
      this.cdr.markForCheck();
      return;
    }
    if (archivo.size > 5 * 1024 * 1024) {
      this.errorPortada = 'La imagen no debe superar 5 MB.';
      input.value = '';
      this.cdr.markForCheck();
      return;
    }
    this.liberarVistaPrevia();
    this.archivoPortada = archivo;
    this.quitarPortada = false; // la nueva imagen reemplaza a la actual
    this.vistaPreviaPortada = URL.createObjectURL(archivo);
    this.errorPortada = '';
  }

  quitarSeleccionPortada(input: HTMLInputElement): void {
    this.liberarVistaPrevia();
    this.archivoPortada = null;
    input.value = '';
  }

  get fuentePortada(): string | null {
    return this.vistaPreviaPortada ?? (this.quitarPortada ? null : this.portadaActual);
  }

  ngOnDestroy(): void {
    this.liberarVistaPrevia();
  }

  private liberarVistaPrevia(): void {
    if (this.vistaPreviaPortada?.startsWith('blob:')) URL.revokeObjectURL(this.vistaPreviaPortada);
    this.vistaPreviaPortada = null;
  }
}
