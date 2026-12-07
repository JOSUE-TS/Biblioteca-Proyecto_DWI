package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.LectorDeudor;
import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.Reporte;
import com.example.biblioteca.servicio.ReporteServicio;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reportes")
public class ReporteControlador {
    private final ReporteServicio servicio;

    public ReporteControlador(ReporteServicio servicio) { this.servicio = servicio; }

    @GetMapping
    public Reporte generar() { return servicio.generar(); }

    /** Tabla de préstamos vencidos, paginada y con búsqueda por libro, lector o DNI. */
    @GetMapping("/vencidos")
    public Pagina<Reporte.PrestamoVencido> vencidos(@RequestParam(defaultValue = "") String q,
                                                    @RequestParam(defaultValue = "0") int pagina,
                                                    @RequestParam(defaultValue = "10") int tamano) {
        return servicio.vencidos(q, pagina, tamano);
    }

    /** Tabla de lectores con multas pendientes, paginada y con búsqueda por libro, lector o DNI. */
    @GetMapping("/deudores")
    public Pagina<LectorDeudor> deudores(@RequestParam(defaultValue = "") String q,
                                         @RequestParam(defaultValue = "0") int pagina,
                                         @RequestParam(defaultValue = "10") int tamano) {
        return servicio.deudores(q, pagina, tamano);
    }
}
