package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.PorEntregar;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Préstamos. Dos formas de empezar uno:
 * <ul>
 *   <li>Web ({@link #solicitar}): queda POR_RECOGER con el ejemplar apartado; el administrador lo
 *       entrega en mostrador ({@link #entregar}) y recién ahí empieza a correr el plazo.</li>
 *   <li>Mostrador ({@link #crear} o {@link #entregarReserva}): nace ACTIVO.</li>
 * </ul>
 */
@Service
public class PrestamoServicio {
    private static final Set<String> ESTADOS = Set.of(
            "TODOS", "POR_RECOGER", "ACTIVOS", "POR_VENCER", "VENCIDOS", "DEVUELTOS", "ANULADOS", "MULTAS",
            "MULTAS_PAGADAS", "CON_MULTA");

    private final PrestamoRepositorio prestamos;
    private final LibroRepositorio libros;
    private final LectorRepositorio lectores;
    private final ReservaServicio reservas;
    private final ValidadorLector validador;
    private final ReglasPrestamo reglas;

    public PrestamoServicio(PrestamoRepositorio prestamos, LibroRepositorio libros,
                            LectorRepositorio lectores, ReservaServicio reservas,
                            ValidadorLector validador, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.libros = libros;
        this.lectores = lectores;
        this.reservas = reservas;
        this.validador = validador;
        this.reglas = reglas;
    }

    public List<Prestamo> listar() { return prestamos.findAll(Sort.by(Sort.Direction.DESC, "id")); }

    @Transactional
    public List<Prestamo> listarPorLector(Long lectorId) {
        expirarSolicitudes();
        return prestamos.buscarPorLector(lectorId);
    }

    /** Préstamos que ya terminaron (historial del lector). */
    static final Set<Prestamo.Etapa> TERMINADOS =
            EnumSet.of(Prestamo.Etapa.DEVUELTO, Prestamo.Etapa.CANCELADO, Prestamo.Etapa.EXPIRADO);

    /** Historial paginado del lector (devueltos, cancelados y expirados), del más reciente al más antiguo. */
    @Transactional
    public Pagina<Prestamo> historialDeLector(Long lectorId, String texto, int pagina, int tamano) {
        expirarSolicitudes();
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano),
                Sort.by(Sort.Direction.DESC, "id"));
        return Pagina.de(prestamos.historialDeLector(lectorId, TERMINADOS, Pagina.patron(texto), orden));
    }

    /**
     * Búsqueda paginada con filtro por estado: TODOS, POR_RECOGER, ACTIVOS, POR_VENCER, VENCIDOS,
     * DEVUELTOS, ANULADOS (cancelados o expirados), MULTAS (pendientes), MULTAS_PAGADAS o CON_MULTA.
     */
    @Transactional
    public Pagina<Prestamo> buscar(String texto, String estado, int pagina, int tamano) {
        return buscar(texto, estado, null, null, null, pagina, tamano);
    }

    /**
     * Igual que {@link #buscar(String, String, int, int)} con filtros opcionales: lector (historial de un
     * lector desde el panel) y año / mes del préstamo. Un mes sin año se ignora.
     */
    @Transactional
    public Pagina<Prestamo> buscar(String texto, String estado, Long lectorId, Integer anio, Integer mes,
                                   int pagina, int tamano) {
        expirarSolicitudes();
        LocalDate desde = LocalDate.of(1900, 1, 1);
        LocalDate hasta = LocalDate.of(9999, 12, 31);
        boolean sinFecha = anio == null;
        if (anio != null) {
            if (anio < 1900 || anio > 9999) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Año no válido");
            if (mes != null && (mes < 1 || mes > 12)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mes no válido");
            desde = mes == null ? LocalDate.of(anio, 1, 1) : LocalDate.of(anio, mes, 1);
            hasta = mes == null ? LocalDate.of(anio, 12, 31) : desde.withDayOfMonth(desde.lengthOfMonth());
        }
        String filtro = estado == null ? "TODOS" : estado.trim().toUpperCase(Locale.ROOT);
        if (!ESTADOS.contains(filtro)) filtro = "TODOS";
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano),
                Sort.by(Sort.Direction.DESC, "id"));
        LocalDate hoy = LocalDate.now();
        return Pagina.de(prestamos.buscar(q, filtro, hoy, reglas.limiteAviso(hoy),
                lectorId == null ? -1L : lectorId, sinFecha, desde, hasta, orden));
    }

    public Prestamo obtener(Long id) {
        return prestamos.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Préstamo no encontrado"));
    }

    // ---- Mostrador: préstamo inmediato ----

    /** El administrador entrega el libro en el momento: el préstamo nace ACTIVO. */
    @Transactional
    public Prestamo crear(Long libroId, Long lectorId, LocalDate fechaEstimada, String observacion) {
        LocalDate hoy = LocalDate.now();
        validarFechaEstimada(fechaEstimada, hoy);
        Lector lector = lector(lectorId);
        var libro = libros.findById(libroId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));

        // Reglas del lector: activo, sin multas, sin vencidos y con cupo disponible.
        validador.verificarPuedePedir(lectorId);
        verificarNoLoTiene(lectorId, libroId);

        // Si tenía un ejemplar apartado por reserva, se le entrega ese; si no, se toma uno del estante.
        boolean teniaApartado = reservas.consumirReservaDisponible(lectorId, libroId);
        if (!teniaApartado) ocuparEjemplar(libroId, lectorId);

        Prestamo prestamo = new Prestamo();
        prestamo.setLector(lector);
        prestamo.setLibro(libros.findById(libroId).orElse(libro));
        prestamo.setEtapa(Prestamo.Etapa.ACTIVO);
        prestamo.setFechaPrestamo(hoy);
        prestamo.setFechaEstimada(fechaEstimada);
        prestamo.setDiasPrestamo((int) ChronoUnit.DAYS.between(hoy, fechaEstimada));
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    // ---- Web: solicitud para recoger en mostrador ----

    /**
     * El lector pide un libro desde la web. Se aparta un ejemplar y la solicitud queda POR_RECOGER
     * hasta hoy + biblioteca.prestamo.dias-recojo. El plazo del préstamo empieza al entregarlo.
     */
    @Transactional
    public Prestamo solicitar(Long libroId, Long lectorId, Integer diasPrestamo, String observacion) {
        validarDias(diasPrestamo);
        Lector lector = lector(lectorId);
        var libro = libros.findById(libroId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));

        // Las solicitudes por recoger cuentan para el límite, igual que los préstamos en curso.
        validador.verificarPuedePedir(lectorId);
        verificarNoLoTiene(lectorId, libroId);
        if (reservas.tieneApartado(lectorId, libroId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Ya tienes un ejemplar de este libro apartado por tu reserva: recógelo en mostrador.");
        }
        ocuparEjemplar(libroId, lectorId);

        LocalDate hoy = LocalDate.now();
        Prestamo prestamo = new Prestamo();
        prestamo.setLector(lector);
        prestamo.setLibro(libros.findById(libroId).orElse(libro));
        prestamo.setEtapa(Prestamo.Etapa.POR_RECOGER);
        prestamo.setFechaSolicitud(hoy);
        prestamo.setDiasPrestamo(diasPrestamo);
        prestamo.setFechaLimiteRecojo(reglas.fechaLimiteRecojo(hoy));
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    /**
     * Entrega en mostrador de una solicitud web: empieza el préstamo.
     * fechaPrestamo = hoy y fechaEstimada = hoy + días elegidos por el lector.
     */
    @Transactional
    public Prestamo entregar(Long id) {
        Prestamo prestamo = obtener(id);
        if (!prestamo.isPorRecoger()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Esta solicitud ya no está pendiente de entrega.");
        }
        LocalDate hoy = LocalDate.now();
        if (prestamo.getFechaLimiteRecojo() != null && prestamo.getFechaLimiteRecojo().isBefore(hoy)) {
            expirar(prestamo);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La solicitud venció el " + prestamo.getFechaLimiteRecojo() + " y el ejemplar se liberó.");
        }
        // Al momento de entregar se revisa de nuevo: pudo suspenderse o atrasarse con otro libro.
        // El cupo no se vuelve a contar: la solicitud ya ocupaba su lugar.
        validador.verificarSinDeudas(prestamo.getLector().getId());
        int dias = prestamo.getDiasPrestamo() == null ? reglas.getPlazoMaximoDias()
                : Math.min(prestamo.getDiasPrestamo(), reglas.getPlazoMaximoDias());
        prestamo.setEtapa(Prestamo.Etapa.ACTIVO);
        prestamo.setFechaPrestamo(hoy);
        prestamo.setFechaEstimada(hoy.plusDays(dias));
        prestamo.setFechaLimiteRecojo(null);
        return prestamos.save(prestamo);
    }

    /**
     * Entrega en mostrador del ejemplar apartado por una reserva: crea el préstamo ACTIVO
     * (fecha = hoy, devolución = hoy + días indicados) y la reserva queda COMPLETADA.
     */
    @Transactional
    public Prestamo entregarReserva(Long reservaId, Integer diasPrestamo, String observacion) {
        validarDias(diasPrestamo);
        Reserva reserva = reservas.obtener(reservaId);
        if (reserva.getEstado() != Reserva.Estado.DISPONIBLE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La reserva no tiene un ejemplar apartado para entregar.");
        }
        Long lectorId = reserva.getLector().getId();
        Long libroId = reserva.getLibro().getId();
        validador.verificarPuedePedir(lectorId);
        verificarNoLoTiene(lectorId, libroId);
        reservas.consumirReservaDisponible(lectorId, libroId);

        LocalDate hoy = LocalDate.now();
        Prestamo prestamo = new Prestamo();
        prestamo.setLector(reserva.getLector());
        prestamo.setLibro(reserva.getLibro());
        prestamo.setEtapa(Prestamo.Etapa.ACTIVO);
        prestamo.setFechaPrestamo(hoy);
        prestamo.setDiasPrestamo(diasPrestamo);
        prestamo.setFechaEstimada(hoy.plusDays(diasPrestamo));
        prestamo.setObservacion(observacion == null || observacion.isBlank() ? "Entrega de reserva" : observacion);
        return prestamos.save(prestamo);
    }

    /**
     * Anula una solicitud por recoger y libera el ejemplar. Si lectorSolicitante no es null,
     * solo el dueño puede cancelarla (el administrador llama con null).
     */
    @Transactional
    public Prestamo cancelarSolicitud(Long id, Long lectorSolicitante) {
        Prestamo prestamo = obtener(id);
        if (lectorSolicitante != null && !prestamo.getLector().getId().equals(lectorSolicitante)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta solicitud no te pertenece.");
        }
        if (!prestamo.isPorRecoger()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se puede cancelar una solicitud que aún no se ha recogido.");
        }
        prestamo.setEtapa(Prestamo.Etapa.CANCELADO);
        prestamo.setFechaLimiteRecojo(null);
        Prestamo guardado = prestamos.save(prestamo);
        reservas.entregarEjemplarDevuelto(prestamo.getLibro().getId());
        return guardado;
    }

    /** Las solicitudes que no se recogieron a tiempo pasan a EXPIRADO y liberan el ejemplar. */
    @Scheduled(cron = "0 5 * * * *")
    @Transactional
    public int expirarSolicitudes() {
        List<Prestamo> vencidas = prestamos.findByEtapaAndFechaLimiteRecojoBefore(
                Prestamo.Etapa.POR_RECOGER, LocalDate.now());
        vencidas.forEach(this::expirar);
        return vencidas.size();
    }

    /** Pestaña "Por entregar": solicitudes web y reservas apartadas, de un DNI o de todos. */
    @Transactional
    public PorEntregar porEntregar(String dni) {
        expirarSolicitudes();
        String limpio = dni == null ? "" : dni.trim();
        Lector lector = null;
        if (!limpio.isEmpty()) {
            if (!limpio.matches("\\d{8}")) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos.");
            }
            lector = lectores.findByDni(limpio).orElseThrow(() -> new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "No hay ningún lector registrado con el DNI " + limpio + "."));
        }
        return new PorEntregar(lector, prestamos.porRecoger(limpio), reservas.apartadas(limpio));
    }

    // ---- Préstamos en curso ----

    /**
     * Edición del administrador. Si la fecha estimada se extiende, cuenta como renovación y se aplican
     * las mismas reglas que en PUT /prestamos/{id}/renovar. Si se adelanta, no puede quedar antes de hoy.
     * En solicitudes por recoger, canceladas o expiradas solo se cambia la observación.
     */
    @Transactional
    public Prestamo actualizar(Long id, LocalDate fechaEstimada, String observacion) {
        Prestamo prestamo = obtener(id);
        LocalDate actual = prestamo.getFechaEstimada();
        boolean cambiaFecha = fechaEstimada != null && !fechaEstimada.equals(actual);
        if (cambiaFecha && prestamo.getEtapa() != Prestamo.Etapa.ACTIVO
                && prestamo.getEtapa() != Prestamo.Etapa.DEVUELTO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha de devolución se fija al entregar el libro: aquí solo puedes cambiar la observación.");
        }
        if (cambiaFecha && fechaEstimada.isAfter(actual)) {
            aplicarRenovacion(prestamo, fechaEstimada);
        } else if (cambiaFecha) {
            if (prestamo.getEtapa() == Prestamo.Etapa.DEVUELTO) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No se puede cambiar la fecha de un préstamo ya devuelto.");
            }
            if (fechaEstimada.isBefore(prestamo.getFechaPrestamo())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha estimada no puede ser anterior a la fecha del préstamo.");
            }
            if (fechaEstimada.isBefore(LocalDate.now())) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "La fecha estimada no puede ser anterior a hoy.");
            }
            prestamo.setFechaEstimada(fechaEstimada);
        }
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    /**
     * Renueva un préstamo extendiendo su fecha de devolución.
     *
     * @param nuevaFecha fecha pedida; si es null se usa el plazo máximo contado desde hoy.
     * @param lectorSolicitante id del lector que la pide (solo puede renovar los suyos);
     *                          null cuando la pide un administrador.
     */
    @Transactional
    public Prestamo renovar(Long id, LocalDate nuevaFecha, Long lectorSolicitante) {
        Prestamo prestamo = obtener(id);
        if (lectorSolicitante != null && !prestamo.getLector().getId().equals(lectorSolicitante)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este préstamo no te pertenece.");
        }
        LocalDate fecha = nuevaFecha != null ? nuevaFecha : reglas.fechaMaximaDevolucion(LocalDate.now());
        aplicarRenovacion(prestamo, fecha);
        return prestamos.save(prestamo);
    }

    /** Reglas comunes de renovación (lector y administrador). Modifica el préstamo si todo es válido. */
    private void aplicarRenovacion(Prestamo prestamo, LocalDate nuevaFecha) {
        LocalDate hoy = LocalDate.now();
        if (prestamo.getEtapa() == Prestamo.Etapa.DEVUELTO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No se puede renovar un préstamo ya devuelto.");
        }
        if (!prestamo.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Solo se puede renovar un préstamo entregado y en curso.");
        }
        if (prestamo.isVencido()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No se puede renovar un préstamo vencido. Debe devolverse el libro.");
        }
        if (prestamo.getRenovaciones() >= reglas.getMaxRenovaciones()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Este préstamo ya se renovó el máximo de " + reglas.getMaxRenovaciones() + " veces.");
        }
        if (reservas.hayEsperandoOtros(prestamo.getLibro().getId(), prestamo.getLector().getId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No se puede renovar: otros lectores tienen reservado este libro.");
        }
        if (!nuevaFecha.isAfter(prestamo.getFechaEstimada())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La nueva fecha debe ser posterior a la fecha de devolución actual ("
                            + prestamo.getFechaEstimada() + ").");
        }
        LocalDate maxima = reglas.fechaMaximaDevolucion(hoy);
        if (nuevaFecha.isAfter(maxima)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La renovación no puede superar " + reglas.getPlazoMaximoDias()
                            + " días desde hoy (máximo " + maxima + ").");
        }
        prestamo.setFechaEstimada(nuevaFecha);
        prestamo.setRenovaciones(prestamo.getRenovaciones() + 1);
    }

    /** Registra la devolución, calcula la multa por retraso y pasa el ejemplar a la lista de espera. */
    @Transactional
    public Prestamo devolver(Long id) {
        Prestamo prestamo = obtener(id);
        if (prestamo.getEtapa() == Prestamo.Etapa.DEVUELTO) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El libro ya fue devuelto");
        }
        if (!prestamo.isActivo()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Este libro no se ha entregado: no hay nada que devolver.");
        }
        prestamo.setFechaDevolucion(LocalDate.now());
        prestamo.setEtapa(Prestamo.Etapa.DEVUELTO);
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
        // Entregado o por recoger: el ejemplar estaba ocupado y vuelve a circular.
        boolean ocupabaEjemplar = Prestamo.VIGENTES.contains(prestamo.getEtapa());
        prestamos.delete(prestamo);
        if (ocupabaEjemplar) {
            reservas.entregarEjemplarDevuelto(libroId);
        }
    }

    // ---- Reglas internas ----

    private Lector lector(Long lectorId) {
        return lectores.findById(lectorId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Lector no encontrado"));
    }

    private void verificarNoLoTiene(Long lectorId, Long libroId) {
        if (prestamos.existsByLectorIdAndLibroIdAndEtapaIn(lectorId, libroId, Prestamo.VIGENTES)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El lector ya tiene un ejemplar de este libro en préstamo o por recoger.");
        }
    }

    /** Descuenta un ejemplar del estante y cierra la reserva en cola del lector, si tenía una. */
    private void ocuparEjemplar(Long libroId, Long lectorId) {
        if (libros.ocupar(libroId) != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No hay ejemplares disponibles de este libro. Puedes reservarlo para entrar en la lista de espera.");
        }
        reservas.cerrarPendiente(lectorId, libroId);
    }

    private void expirar(Prestamo prestamo) {
        prestamo.setEtapa(Prestamo.Etapa.EXPIRADO);
        prestamos.save(prestamo);
        reservas.entregarEjemplarDevuelto(prestamo.getLibro().getId());
    }

    private void validarDias(Integer dias) {
        if (dias == null || dias < 1 || dias > reglas.getPlazoMaximoDias()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Elige entre 1 y " + reglas.getPlazoMaximoDias() + " días de préstamo.");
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
