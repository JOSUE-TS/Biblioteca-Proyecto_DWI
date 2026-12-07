package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.LibroRanking;
import com.example.biblioteca.dto.Reporte;
import com.example.biblioteca.dto.ResumenCatalogo;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Estadísticas para el panel del administrador. */
@Service
public class ReporteServicio {
    private final PrestamoRepositorio prestamos;
    private final LectorRepositorio lectores;
    private final ReservaRepositorio reservas;
    private final LibroServicio libros;
    private final LibroRepositorio libroRepositorio;
    private final ReglasPrestamo reglas;

    public ReporteServicio(PrestamoRepositorio prestamos, LectorRepositorio lectores,
                           ReservaRepositorio reservas, LibroServicio libros,
                           LibroRepositorio libroRepositorio, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.lectores = lectores;
        this.reservas = reservas;
        this.libros = libros;
        this.libroRepositorio = libroRepositorio;
        this.reglas = reglas;
    }

    @Transactional(readOnly = true)
    public Reporte generar() {
        LocalDate hoy = LocalDate.now();
        ResumenCatalogo catalogo = libros.resumen();

        var indicadores = new Reporte.Indicadores(
                catalogo.titulos(),
                catalogo.ejemplares(),
                catalogo.disponibles(),
                lectores.count(),
                prestamos.countByEtapa(Prestamo.Etapa.ACTIVO),
                prestamos.countByEtapaAndFechaEstimadaBefore(Prestamo.Etapa.ACTIVO, hoy),
                prestamos.countByFechaPrestamoGreaterThanEqual(hoy.withDayOfMonth(1)),
                prestamos.countByEtapa(Prestamo.Etapa.DEVUELTO),
                reservas.countByEstadoIn(Reserva.ACTIVAS),
                cero(prestamos.totalMultasPendientes()),
                cero(prestamos.totalMultasCobradas()));

        List<Reporte.PrestamoVencido> vencidos = prestamos
                .findByEtapaAndFechaEstimadaBeforeOrderByFechaEstimadaAsc(Prestamo.Etapa.ACTIVO, hoy)
                .stream()
                .map(p -> new Reporte.PrestamoVencido(
                        p.getId(),
                        p.getLibro().getTitulo(),
                        p.getLector().getNombreCompleto(),
                        p.getLector().getCodigo(),
                        p.getLector().getCorreo(),
                        p.getFechaEstimada(),
                        p.getDiasRetraso(),
                        reglas.multaPara(p.getDiasRetraso())))
                .toList();

        return new Reporte(indicadores, masPrestados(), vencidos, prestamos.deudores());
    }

    /** Los 5 libros más prestados, con sus autores como texto ("A, B"). */
    private List<LibroRanking> masPrestados() {
        List<Object[]> filas = prestamos.masPrestados(PageRequest.of(0, 5));
        Map<Long, Libro> porId = libroRepositorio.findAllById(
                        filas.stream().map(f -> ((Number) f[0]).longValue()).toList()).stream()
                .collect(Collectors.toMap(Libro::getId, Function.identity()));
        return filas.stream().map(f -> {
            long id = ((Number) f[0]).longValue();
            Libro libro = porId.get(id);
            return new LibroRanking(id, (String) f[1], libro == null ? "" : libro.getAutoresTexto(),
                    ((Number) f[2]).longValue());
        }).toList();
    }

    private static BigDecimal cero(BigDecimal valor) {
        return valor == null ? BigDecimal.ZERO : valor;
    }
}
