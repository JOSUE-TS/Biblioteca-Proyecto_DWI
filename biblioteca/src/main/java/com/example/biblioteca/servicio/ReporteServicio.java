package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Reporte;
import com.example.biblioteca.dto.ResumenCatalogo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

/** Estadísticas para el panel del administrador. */
@Service
public class ReporteServicio {
    private final PrestamoRepositorio prestamos;
    private final UsuarioRepositorio usuarios;
    private final ReservaRepositorio reservas;
    private final LibroServicio libros;
    private final ReglasPrestamo reglas;

    public ReporteServicio(PrestamoRepositorio prestamos, UsuarioRepositorio usuarios,
                           ReservaRepositorio reservas, LibroServicio libros, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.usuarios = usuarios;
        this.reservas = reservas;
        this.libros = libros;
        this.reglas = reglas;
    }

    public Reporte generar() {
        LocalDate hoy = LocalDate.now();
        ResumenCatalogo catalogo = libros.resumen();

        var indicadores = new Reporte.Indicadores(
                catalogo.titulos(),
                catalogo.ejemplares(),
                catalogo.disponibles(),
                usuarios.countByRol(Usuario.Rol.LECTOR),
                prestamos.countByFechaDevolucionIsNull(),
                prestamos.countByFechaDevolucionIsNullAndFechaEstimadaBefore(hoy),
                prestamos.countByFechaPrestamoGreaterThanEqual(hoy.withDayOfMonth(1)),
                prestamos.countByFechaDevolucionIsNotNull(),
                reservas.countByEstadoIn(Reserva.ACTIVAS),
                cero(prestamos.totalMultasPendientes()),
                cero(prestamos.totalMultasCobradas()));

        List<Reporte.PrestamoVencido> vencidos = prestamos
                .findByFechaDevolucionIsNullAndFechaEstimadaBeforeOrderByFechaEstimadaAsc(hoy)
                .stream()
                .map(p -> new Reporte.PrestamoVencido(
                        p.getId(),
                        p.getLibro().getTitulo(),
                        p.getUsuario().getNombre() + " " + p.getUsuario().getApellido(),
                        p.getUsuario().getCodigo(),
                        p.getUsuario().getEmail(),
                        p.getFechaEstimada(),
                        p.getDiasRetraso(),
                        reglas.multaPara(p.getDiasRetraso())))
                .toList();

        return new Reporte(indicadores, prestamos.masPrestados(PageRequest.of(0, 5)), vencidos,
                prestamos.deudores());
    }

    private static BigDecimal cero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
