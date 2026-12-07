package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.servicio.LectorServicio;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/** Lectores (clientes) de la biblioteca. Solo administrador. */
@RestController
@RequestMapping("/lectores")
public class LectorControlador {
    private final LectorServicio servicio;

    public LectorControlador(LectorServicio servicio) { this.servicio = servicio; }

    /** q: nombres, apellidos, DNI, código o correo. estado: TODOS, ACTIVO o SUSPENDIDO. */
    @GetMapping("/pagina")
    public Pagina<Lector> pagina(@RequestParam(defaultValue = "") String q,
                                 @RequestParam(defaultValue = "TODOS") String estado,
                                 @RequestParam(defaultValue = "0") int pagina,
                                 @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, estado, pagina, tamano);
    }

    @GetMapping("/dni/{dni}")
    public Lector porDni(@PathVariable String dni) { return servicio.porDni(dni); }

    @GetMapping("/{id}")
    public Lector obtener(@PathVariable Long id) { return servicio.obtener(id); }

    /** Registro en mostrador (sin cuenta web). */
    @PostMapping
    public Lector crear(@Valid @RequestBody Lector dato) { return servicio.crear(dato); }

    @PutMapping("/{id}")
    public Lector actualizar(@PathVariable Long id, @Valid @RequestBody Lector dato) {
        return servicio.actualizar(id, dato);
    }

    @PutMapping("/{id}/suspender")
    public Lector suspender(@PathVariable Long id) { return servicio.cambiarEstado(id, Lector.Estado.SUSPENDIDO); }

    @PutMapping("/{id}/activar")
    public Lector activar(@PathVariable Long id) { return servicio.cambiarEstado(id, Lector.Estado.ACTIVO); }
}
