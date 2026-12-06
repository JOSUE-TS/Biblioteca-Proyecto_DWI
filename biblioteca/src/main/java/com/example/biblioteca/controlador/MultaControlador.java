package com.example.biblioteca.controlador;

import com.example.biblioteca.modelo.Multa;
import com.example.biblioteca.servicio.MultaServicio;
import java.util.List;
import org.springframework.web.bind.annotation.*;

/** Multas y sus pagos integrados en un único módulo administrativo. */
@RestController
@RequestMapping("/multas-pagos")
public class MultaControlador {
    private final MultaServicio servicio;
    public MultaControlador(MultaServicio servicio) { this.servicio = servicio; }

    @GetMapping
    public List<Multa> listar() { return servicio.listar(); }
    @GetMapping("/{id}")
    public Multa obtener(@PathVariable Long id) { return servicio.obtener(id); }
    @PutMapping("/{id}/pagar")
    public Multa pagar(@PathVariable Long id) { return servicio.pagar(id); }
}
