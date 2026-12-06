package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LibroServicio {
    private final LibroRepositorio libros;
    private final CategoriaRepositorio categorias;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservas;

    public LibroServicio(LibroRepositorio libros, CategoriaRepositorio categorias,
                         PrestamoRepositorio prestamos, ReservaRepositorio reservas) {
        this.libros = libros;
        this.categorias = categorias;
        this.prestamos = prestamos;
        this.reservas = reservas;
    }

    public List<Libro> listar() { return libros.findAll(); }

    public Libro obtener(Long id) {
        return libros.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));
    }

    private void verificarIsbn(Libro libro, Long idActual) {
        String isbn = libro.getIsbn();
        libro.setIsbn(isbn == null || isbn.isBlank() ? null : isbn.trim());
        if (libro.getIsbn() != null && libros.findByIsbn(libro.getIsbn())
                .filter(otro -> !otro.getId().equals(idActual)).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese ISBN ya pertenece a otro libro del catálogo.");
        }
    }

    private void verificarCategoria(Libro libro) {
        if (libro.getCategoria() != null) {
            Long id = libro.getCategoria().getId();
            if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el ID de la categoría");
            libro.setCategoria(categorias.bloquearPorId(id).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada")));
        }
    }

    @Transactional
    public Libro crear(Libro dato) {
        dato.setId(null);
        verificarIsbn(dato, null);
        int cantidad = dato.getEjemplaresTotales();
        if (cantidad < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe registrar al menos un ejemplar");
        dato.setEjemplaresTotales(cantidad);
        dato.setEjemplaresDisponibles(cantidad);
        dato.setDisponible(true);
        verificarCategoria(dato);
        return libros.save(dato);
    }

    @Transactional
    public Libro actualizar(Long id, Libro dato) {
        Libro actual = obtener(id);
        verificarIsbn(dato, id);
        verificarCategoria(dato);
        actual.setTitulo(dato.getTitulo());
        actual.setAutor(dato.getAutor());
        actual.setCoautores(dato.getCoautores());
        actual.setEditorial(dato.getEditorial());
        actual.setIsbn(dato.getIsbn());
        actual.setAnioPublicacion(dato.getAnioPublicacion());
        actual.setCategoria(dato.getCategoria());
        if (dato.getEjemplaresTotales() > 0) {
            int prestados = actual.getEjemplaresTotales() - actual.getEjemplaresDisponibles();
            if (dato.getEjemplaresTotales() < prestados) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No puede reducir el inventario por debajo de los ejemplares prestados");
            }
            if (dato.getEjemplaresTotales() < actual.getEjemplaresTotales()
                    && reservas.existsByLibro_Id(id)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "No se puede reducir el inventario de un libro con reservas asociadas");
            }
            actual.setEjemplaresTotales(dato.getEjemplaresTotales());
            actual.setEjemplaresDisponibles(dato.getEjemplaresTotales() - prestados);
            actual.setDisponible(actual.getEjemplaresDisponibles() > 0);
        }
        return libros.save(actual);
    }

    public Libro actualizarPortada(Long id, String portadaUrl) {
        Libro actual = obtener(id);

        actual.setPortadaUrl(portadaUrl);
        return libros.save(actual);
    }

    public void eliminar(Long id) {
        Libro libro = obtener(id);
        if (prestamos.existsByLibro_IdAndFechaDevolucionIsNull(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede retirar el libro porque tiene un préstamo pendiente de devolución");
        }
        if (prestamos.existsByLibro_Id(id) || reservas.existsByLibro_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar el libro porque conserva préstamos o reservas asociados");
        }
        libros.delete(libro);
    }
}
