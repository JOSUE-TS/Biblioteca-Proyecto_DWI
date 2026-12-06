package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Reporte;
import com.example.biblioteca.servicio.ReporteServicio;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reportes")
public class ReporteControlador {
    private final ReporteServicio servicio;

    public ReporteControlador(ReporteServicio servicio) { this.servicio = servicio; }

    @GetMapping
    public Reporte generar() { return servicio.generar(); }
}
