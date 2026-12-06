package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Categoria;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoriaServicio {
    private final CategoriaRepositorio repositorio;
    private final LibroRepositorio libros;
    private final PrestamoRepositorio prestamos;

    public CategoriaServicio(CategoriaRepositorio repositorio, LibroRepositorio libros,
                             PrestamoRepositorio prestamos) {
        this.repositorio = repositorio;
        this.libros = libros;
        this.prestamos = prestamos;
    }

    public List<Categoria> listar() { return repositorio.findAll(); }

    public Categoria obtener(Long id) {
        return repositorio.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
    }

    public Categoria crear(Categoria dato) {
        dato.setId(null);
        return repositorio.save(dato);
    }

    public Categoria actualizar(Long id, Categoria dato) {
        Categoria actual = obtener(id);
        actual.setNombre(dato.getNombre());
        actual.setDescripcion(dato.getDescripcion());
        return repositorio.save(actual);
    }

    @Transactional
    public void eliminar(Long id) {
        Categoria categoria = repositorio.bloquearPorId(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada"));
        if (prestamos.existsByLibro_Categoria_IdAndFechaDevolucionIsNull(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede retirar la categoría porque tiene libros con préstamos pendientes de devolución");
        }
        if (libros.existsByCategoria_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar la categoría porque tiene libros asociados");
        }
        repositorio.delete(categoria);
    }
}
