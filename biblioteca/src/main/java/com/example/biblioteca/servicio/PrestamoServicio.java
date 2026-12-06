package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PrestamoServicio {
    private static final Set<String> ESTADOS = Set.of("TODOS", "ACTIVOS", "VENCIDOS", "DEVUELTOS", "MULTAS");

    private final PrestamoRepositorio prestamos;
    private final LibroRepositorio libros;
    private final UsuarioRepositorio usuarios;
    private final ReservaServicio reservas;
    private final ValidadorLector validador;
    private final ReglasPrestamo reglas;

    public PrestamoServicio(PrestamoRepositorio prestamos, LibroRepositorio libros,
                            UsuarioRepositorio usuarios, ReservaServicio reservas,
                            ValidadorLector validador, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.libros = libros;
        this.usuarios = usuarios;
        this.reservas = reservas;
        this.validador = validador;
        this.reglas = reglas;
    }

    public List<Prestamo> listar() { return prestamos.findAll(Sort.by(Sort.Direction.DESC, "id")); }

    public List<Prestamo> listarPorUsuario(Long usuarioId) {
        return prestamos.buscarPorUsuario(usuarioId);
    }

    /** Búsqueda paginada con filtro por estado: TODOS, ACTIVOS, VENCIDOS, DEVUELTOS o MULTAS. */
    public Pagina<Prestamo> buscar(String texto, String estado, int pagina, int tamano) {
        String filtro = estado == null ? "TODOS" : estado.trim().toUpperCase(Locale.ROOT);
        if (!ESTADOS.contains(filtro)) filtro = "TODOS";
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 100),
                Sort.by(Sort.Direction.DESC, "id"));
        return Pagina.de(prestamos.buscar(q, filtro, LocalDate.now(), orden));
    }

    public Prestamo obtener(Long id) {
        return prestamos.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Préstamo no encontrado"));
    }

    @Transactional
    public Prestamo crear(Long libroId, Long usuarioId, LocalDate fechaEstimada, String observacion) {
        LocalDate hoy = LocalDate.now();
        validarFechaEstimada(fechaEstimada, hoy);
        var usuario = usuarios.findById(usuarioId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        var libro = libros.findById(libroId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));

        // Reglas del lector: sin multas, sin vencidos y con cupo disponible.
        validador.verificarPuedePedir(usuarioId);
        if (prestamos.existsByUsuarioIdAndLibroIdAndFechaDevolucionIsNull(usuarioId, libroId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El lector ya tiene un ejemplar de este libro en préstamo.");
        }

        // Si tenía un ejemplar apartado por reserva, se le entrega ese; si no, se toma uno del estante.
        boolean teniaApartado = reservas.consumirReservaDisponible(usuarioId, libroId);
        if (!teniaApartado) {
            if (libros.ocupar(libroId) != 1) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No hay ejemplares disponibles de este libro. Puedes reservarlo para entrar en la lista de espera.");
            }
            reservas.cerrarPendiente(usuarioId, libroId);
        }

        Prestamo prestamo = new Prestamo();
        prestamo.setUsuario(usuario);
        prestamo.setLibro(libros.findById(libroId).orElse(libro));
        prestamo.setFechaPrestamo(hoy);
        prestamo.setFechaEstimada(fechaEstimada);
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    /**
     * El administrador puede cambiar la observación y renovar la fecha estimada
     * (como máximo el plazo permitido contado desde hoy).
     */
    @Transactional
    public Prestamo actualizar(Long id, LocalDate fechaEstimada, String observacion) {
        Prestamo prestamo = obtener(id);
        if (fechaEstimada == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha estimada es obligatoria.");
        }
        if (!fechaEstimada.equals(prestamo.getFechaEstimada())) {
            if (prestamo.getFechaDevolucion() != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No se puede cambiar la fecha de un préstamo ya devuelto.");
            }
            if (fechaEstimada.isBefore(prestamo.getFechaPrestamo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha estimada no puede ser anterior a la fecha del préstamo.");
            }
            LocalDate maxima = reglas.fechaMaximaDevolucion(LocalDate.now());
            if (fechaEstimada.isAfter(maxima)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La renovación no puede superar " + reglas.getPlazoMaximoDias()
                                + " días desde hoy (máximo " + maxima + ").");
            }
        }
        prestamo.setFechaEstimada(fechaEstimada);
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    /** Registra la devolución, calcula la multa por retraso y pasa el ejemplar a la lista de espera. */
    @Transactional
    public Prestamo devolver(Long id) {
        Prestamo prestamo = obtener(id);
        if (prestamo.getFechaDevolucion() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El libro ya fue devuelto");
        }
        prestamo.setFechaDevolucion(LocalDate.now());
        long diasRetraso = prestamo.getDiasRetraso();
        if (diasRetraso > 0) {
            prestamo.setMulta(reglas.multaPara(diasRetraso));
            prestamo.setMultaPagada(false);
        }
        Prestamo guardado = prestamos.save(prestamo);
        reservas.entregarEjemplarDevuelto(prestamo.getLibro().getId());
        return guardado;
    }

    @Transactional
    public Prestamo pagarMulta(Long id) {
        Prestamo prestamo = obtener(id);
        if (!prestamo.isMultaPendiente()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Este préstamo no tiene multas pendientes.");
        }
        prestamo.setMultaPagada(true);
        prestamo.setFechaPagoMulta(LocalDate.now());
        return prestamos.save(prestamo);
    }

    @Transactional
    public void eliminar(Long id) {
        Prestamo prestamo = obtener(id);
        if (prestamo.isMultaPendiente()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El préstamo tiene una multa pendiente. Regístrala como pagada antes de eliminarlo.");
        }
        Long libroId = prestamo.getLibro().getId();
        boolean seguiaPrestado = prestamo.getFechaDevolucion() == null;
        prestamos.delete(prestamo);
        if (seguiaPrestado) {
            reservas.entregarEjemplarDevuelto(libroId);
        }
    }

    private void validarFechaEstimada(LocalDate fechaEstimada, LocalDate hoy) {
        if (fechaEstimada == null || fechaEstimada.isBefore(hoy)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha de devolución no puede ser anterior a hoy.");
        }
        LocalDate maxima = reglas.fechaMaximaDevolucion(hoy);
        if (fechaEstimada.isAfter(maxima)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El plazo máximo de préstamo es de " + reglas.getPlazoMaximoDias()
                            + " días: la devolución debe ser como máximo el " + maxima + ".");
        }
    }
}
