package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.servicio.AutorServicio;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

/** Autores. Listar: lectores y administradores; crear, editar y eliminar: solo administrador. */
@RestController
@RequestMapping("/autores")
public class AutorControlador {
    private final AutorServicio servicio;

    public AutorControlador(AutorServicio servicio) { this.servicio = servicio; }

    @GetMapping
    public List<Autor> listar(@RequestParam(defaultValue = "") String q) { return servicio.listar(q); }

    /** Listado paginado con búsqueda por nombre. GET /autores (sin paginar) se mantiene para el formulario de libro. */
    @GetMapping("/pagina")
    public Pagina<Autor> pagina(@RequestParam(defaultValue = "") String q,
                                @RequestParam(defaultValue = "0") int pagina,
                                @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, pagina, tamano);
    }

    @GetMapping("/{id}")
    public Autor obtener(@PathVariable Long id) { return servicio.obtener(id); }

    @PostMapping
    public Autor crear(@Valid @RequestBody Autor dato) { return servicio.crear(dato); }

    @PutMapping("/{id}")
    public Autor actualizar(@PathVariable Long id, @Valid @RequestBody Autor dato) {
        return servicio.actualizar(id, dato);
    }

    /** 409 si el autor figura en algún libro. */
    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id) { servicio.eliminar(id); }
}
