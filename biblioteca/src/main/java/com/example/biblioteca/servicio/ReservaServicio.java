package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Lista de espera de libros.
 *
 * Flujo: un lector reserva un libro sin ejemplares (PENDIENTE). Cuando se devuelve un
 * ejemplar, en lugar de volver al estante se aparta para la reserva más antigua
 * (DISPONIBLE) durante unos días. Si el lector lo retira, la reserva queda COMPLETADA;
 * si no lo retira a tiempo, EXPIRA y el ejemplar pasa al siguiente de la cola.
 */
@Service
public class ReservaServicio {
    private final ReservaRepositorio reservas;
    private final LibroRepositorio libros;
    private final UsuarioRepositorio usuarios;
    private final PrestamoRepositorio prestamos;
    private final ValidadorLector validador;
    private final ReglasPrestamo reglas;

    public ReservaServicio(ReservaRepositorio reservas, LibroRepositorio libros,
                           UsuarioRepositorio usuarios, PrestamoRepositorio prestamos,
                           ValidadorLector validador, ReglasPrestamo reglas) {
        this.reservas = reservas;
        this.libros = libros;
        this.usuarios = usuarios;
        this.prestamos = prestamos;
        this.validador = validador;
        this.reglas = reglas;
    }

    @Transactional
    public List<Reserva> listarActivas() {
        expirarVencidas();
        return conPosicion(reservas.findByEstadoInOrderByFechaReservaAsc(Reserva.ACTIVAS));
    }

    @Transactional
    public List<Reserva> listarPorUsuario(Long usuarioId) {
        expirarVencidas();
        return conPosicion(reservas.findByUsuarioIdOrderByFechaReservaDesc(usuarioId));
    }

    public Reserva obtener(Long id) {
        return reservas.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada"));
    }

    @Transactional
    public Reserva reservar(Long libroId, Long usuarioId) {
        Usuario usuario = usuarios.findById(usuarioId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        Libro libro = libros.findById(libroId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));

        validador.verificarSinDeudas(usuarioId);
        if (libro.getEjemplaresDisponibles() > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Hay ejemplares disponibles de este libro: solicita el préstamo directamente.");
        }
        if (prestamos.existsByUsuarioIdAndLibroIdAndFechaDevolucionIsNull(usuarioId, libroId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ya tienes este libro en préstamo.");
        }
        if (reservas.existsByUsuarioIdAndLibroIdAndEstadoIn(usuarioId, libroId, Reserva.ACTIVAS)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ya tienes una reserva activa de este libro.");
        }
        if (reservas.countByUsuarioIdAndEstadoIn(usuarioId, Reserva.ACTIVAS) >= reglas.getMaxReservasActivas()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Alcanzaste el límite de " + reglas.getMaxReservasActivas() + " reservas activas.");
        }

        Reserva reserva = new Reserva();
        reserva.setLibro(libro);
        reserva.setUsuario(usuario);
        reserva.setFechaReserva(LocalDateTime.now());
        reserva.setEstado(Reserva.Estado.PENDIENTE);
        Reserva guardada = reservas.save(reserva);
        guardada.setPosicion(posicionDe(guardada));
        return guardada;
    }

    /**
     * Cancela una reserva. Si usuarioId no es null, solo el dueño puede cancelarla
     * (el administrador llama con null).
     */
    @Transactional
    public Reserva cancelar(Long id, Long usuarioId) {
        Reserva reserva = obtener(id);
        if (usuarioId != null && !reserva.getUsuario().getId().equals(usuarioId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Esta reserva no te pertenece.");
        }
        if (!reserva.isActiva()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La reserva ya no está activa.");
        }
        boolean teniaEjemplarApartado = reserva.getEstado() == Reserva.Estado.DISPONIBLE;
        reserva.setEstado(Reserva.Estado.CANCELADA);
        reserva.setFechaLimite(null);
        Reserva guardada = reservas.save(reserva);
        if (teniaEjemplarApartado) {
            entregarEjemplarDevuelto(reserva.getLibro().getId());
        }
        return guardada;
    }

    /**
     * Destino de un ejemplar que vuelve a la biblioteca: si hay alguien esperando se le aparta,
     * si no, vuelve al estante (se suma a los disponibles).
     */
    @Transactional
    public void entregarEjemplarDevuelto(Long libroId) {
        if (!apartarParaSiguiente(libroId)) {
            libros.liberar(libroId);
        }
    }

    /**
     * Si el lector tenía un ejemplar apartado de este libro, marca la reserva como completada
     * y devuelve true (el ejemplar ya estaba descontado de los disponibles).
     */
    @Transactional
    public boolean consumirReservaDisponible(Long usuarioId, Long libroId) {
        Optional<Reserva> apartada = reservas.findFirstByUsuarioIdAndLibroIdAndEstado(
                usuarioId, libroId, Reserva.Estado.DISPONIBLE);
        apartada.ifPresent(r -> {
            r.setEstado(Reserva.Estado.COMPLETADA);
            reservas.save(r);
        });
        return apartada.isPresent();
    }

    /** Si el lector tenía una reserva pendiente (en cola) de este libro, se da por atendida. */
    @Transactional
    public void cerrarPendiente(Long usuarioId, Long libroId) {
        reservas.findFirstByUsuarioIdAndLibroIdAndEstado(usuarioId, libroId, Reserva.Estado.PENDIENTE)
                .ifPresent(r -> {
                    r.setEstado(Reserva.Estado.COMPLETADA);
                    reservas.save(r);
                });
    }

    /**
     * Aparta ejemplares libres para la cola (se usa cuando el administrador aumenta el inventario).
     * Modifica el libro en memoria; quien llama debe guardarlo.
     */
    @Transactional
    public void apartarEjemplaresLibres(Libro libro) {
        while (libro.getEjemplaresDisponibles() > 0 && apartarParaSiguiente(libro.getId())) {
            libro.setEjemplaresDisponibles(libro.getEjemplaresDisponibles() - 1);
        }
        libro.setDisponible(libro.getEjemplaresDisponibles() > 0);
    }

    /** Las reservas con ejemplar apartado que no se retiraron a tiempo pasan a EXPIRADA. */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public int expirarVencidas() {
        List<Reserva> vencidas = reservas.findByEstadoAndFechaLimiteBefore(
                Reserva.Estado.DISPONIBLE, LocalDate.now());
        for (Reserva r : vencidas) {
            r.setEstado(Reserva.Estado.EXPIRADA);
            reservas.save(r);
            entregarEjemplarDevuelto(r.getLibro().getId());
        }
        return vencidas.size();
    }

    private boolean apartarParaSiguiente(Long libroId) {
        Optional<Reserva> siguiente = reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(
                libroId, Reserva.Estado.PENDIENTE);
        siguiente.ifPresent(r -> {
            r.setEstado(Reserva.Estado.DISPONIBLE);
            r.setFechaLimite(LocalDate.now().plusDays(reglas.getDiasRetencionReserva()));
            reservas.save(r);
        });
        return siguiente.isPresent();
    }

    private List<Reserva> conPosicion(List<Reserva> lista) {
        lista.forEach(r -> r.setPosicion(posicionDe(r)));
        return lista;
    }

    private Integer posicionDe(Reserva r) {
        if (r.getEstado() != Reserva.Estado.PENDIENTE) return null;
        long antes = reservas.countByLibroIdAndEstadoAndFechaReservaBefore(
                r.getLibro().getId(), Reserva.Estado.PENDIENTE, r.getFechaReserva());
        return (int) antes + 1;
    }
}
