package com.example.biblioteca.controlador;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.servicio.LibroServicio;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Administra autores y editoriales como atributos del catálogo existente. */
@org.springframework.transaction.annotation.Transactional
@RestController
@RequestMapping("/admin/catalogo")
public class CatalogoAdministrativoControlador {
    private final LibroRepositorio libros;
    private final LibroServicio servicio;

    public CatalogoAdministrativoControlador(LibroRepositorio libros, LibroServicio servicio) {
        this.libros = libros;
        this.servicio = servicio;
    }

    public record CambioNombre(String nombre) { }
    public record AutorResumen(String nombre, long libros) { }
    public record EditorialResumen(String nombre, long libros) { }

    @GetMapping("/autores")
    public List<AutorResumen> autores() {
        var conteo = new java.util.TreeMap<String, Long>(String.CASE_INSENSITIVE_ORDER);
        for (Libro libro : libros.findAll()) {
            var nombres = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            libro.nombresAutores().forEach(nombres::add);
            nombres.forEach(n -> conteo.merge(n, 1L, Long::sum));
        }
        return conteo.keySet().stream()
                .map(nombre -> new AutorResumen(nombre, conteo.get(nombre)))
                .toList();
    }

    @GetMapping("/editoriales")
    public List<EditorialResumen> editoriales() {
        return libros.listarEditoriales().stream()
                .map(nombre -> new EditorialResumen(nombre, libros.findByEditorialIgnoreCase(nombre).size()))
                .toList();
    }

    @PutMapping("/autores/{nombre}")
    public List<Libro> renombrarAutor(@PathVariable String nombre, @RequestBody CambioNombre cambio) {
        String nuevoNombre = validarNombre(cambio);
        List<Libro> asociados = libros.findAll().stream().filter(l -> l.nombresAutores().anyMatch(nombre::equalsIgnoreCase)).toList();
        if (asociados.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Autor no encontrado");
        for (Libro libro : asociados) {
            if (nombre.equalsIgnoreCase(libro.getAutor())) libro.setAutor(nuevoNombre);
            libro.getCoautores().replaceAll(n -> nombre.equalsIgnoreCase(n) ? nuevoNombre : n);
            var vistos = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
            vistos.add(libro.getAutor());
            libro.getCoautores().removeIf(n -> !vistos.add(n));
        }
        return libros.saveAll(asociados);
    }

    @DeleteMapping("/autores/{nombre}")
    public void eliminarAutor(@PathVariable String nombre) {
        if (libros.findAll().stream().noneMatch(l -> l.nombresAutores().anyMatch(nombre::equalsIgnoreCase))) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Autor no encontrado");
        throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar el autor porque tiene libros asociados");
    }

    @PutMapping("/editoriales/{nombre}")
    public List<Libro> renombrarEditorial(@PathVariable String nombre, @RequestBody CambioNombre cambio) {
        String nuevaEditorial = validarNombre(cambio);
        List<Libro> asociados = libros.findByEditorialIgnoreCase(nombre);
        if (asociados.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Editorial no encontrada");
        asociados.forEach(libro -> libro.setEditorial(nuevaEditorial));
        return libros.saveAll(asociados);
    }

    @DeleteMapping("/editoriales/{nombre}")
    public void eliminarEditorial(@PathVariable String nombre) {
        if (!libros.existsByEditorialIgnoreCase(nombre)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Editorial no encontrada");
        throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar la editorial porque tiene libros asociados");
    }

    private String validarNombre(CambioNombre cambio) {
        if (cambio == null || cambio.nombre() == null || cambio.nombre().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre es obligatorio");
        }
        return cambio.nombre().trim();
    }
}
