package com.example.biblioteca.controlador;

import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/reportes")
public class ReporteControlador {
    private final LibroRepositorio libros;
    private final PrestamoRepositorio prestamos;
    private final UsuarioRepositorio usuarios;

    public ReporteControlador(LibroRepositorio libros, PrestamoRepositorio prestamos,
                              UsuarioRepositorio usuarios) {
        this.libros = libros;
        this.prestamos = prestamos;
        this.usuarios = usuarios;
    }

    public record Resumen(long totalLibros, long ejemplares, long disponibles,
                          long prestamosActivos, long prestamosVencidos, long totalUsuarios) { }
    public record PrestamoActividad(Long id, String titulo, String usuario, String email,
                                    LocalDate fechaPrestamo, LocalDate fechaEstimada,
                                    LocalDate fechaDevolucion) { }

    @GetMapping("/resumen")
    public Resumen resumen() {
        var todos = libros.findAll();
        var hoy = LocalDate.now();
        var registros = prestamos.findAll();
        return new Resumen(todos.size(),
                todos.stream().mapToLong(l -> l.getEjemplaresTotales()).sum(),
                todos.stream().mapToLong(l -> l.getEjemplaresDisponibles()).sum(),
                registros.stream().filter(p -> p.getFechaDevolucion() == null).count(),
                registros.stream().filter(p -> p.getFechaDevolucion() == null && p.getFechaEstimada().isBefore(hoy)).count(),
                usuarios.count());
    }

    @GetMapping("/prestamos")
    public List<PrestamoActividad> actividadPrestamos() {
        return prestamos.findAll().stream()
                .sorted((a, b) -> b.getFechaPrestamo().compareTo(a.getFechaPrestamo()))
                .map(p -> new PrestamoActividad(p.getId(), p.getLibro().getTitulo(),
                        p.getUsuario().getNombre() + " " + p.getUsuario().getApellido(),
                        p.getUsuario().getEmail(), p.getFechaPrestamo(), p.getFechaEstimada(),
                        p.getFechaDevolucion()))
                .toList();
    }
}
