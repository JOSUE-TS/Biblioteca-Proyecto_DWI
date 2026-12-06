package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReservaServicio {
    private final ReservaRepositorio reservas;
    private final LibroRepositorio libros;
    private final UsuarioRepositorio usuarios;
    private final PrestamoServicio prestamos;
    public ReservaServicio(ReservaRepositorio reservas, LibroRepositorio libros, UsuarioRepositorio usuarios,
                          PrestamoServicio prestamos) {
        this.reservas = reservas; this.libros = libros; this.usuarios = usuarios; this.prestamos = prestamos;
    }
    public List<Reserva> listar() { return reservas.findAll(); }
    public List<Reserva> listarDeUsuario(Long id) { return reservas.findByUsuario_IdOrderByFechaSolicitudDesc(id); }

    @Transactional
    public Reserva crear(Long libroId, Long usuarioId, LocalDate fechaPrestamo) {
        LocalDate hoy = LocalDate.now();
        if (fechaPrestamo == null || fechaPrestamo.isBefore(hoy) || fechaPrestamo.isAfter(hoy.plusDays(15)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La fecha solicitada debe estar entre hoy y los próximos 15 días");
        var libro = libros.bloquearPorId(libroId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));
        var usuario = usuarios.findById(usuarioId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        if (reservas.existsByLibro_IdAndUsuario_IdAndEstado(libroId, usuarioId, Reserva.Estado.PENDIENTE))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya tienes una solicitud pendiente para este libro. Consulta su estado en Mis reservas.");
        if (libro.getEjemplaresDisponibles() < 1)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No hay ejemplares disponibles para crear la reserva");
        Reserva reserva = new Reserva(); reserva.setLibro(libro); reserva.setUsuario(usuario);
        reserva.setFechaSolicitud(LocalDate.now()); reserva.setEstado(Reserva.Estado.PENDIENTE);
        reserva.setFechaPrestamo(fechaPrestamo);
        return reservas.save(reserva);
    }

    @Transactional
    public Reserva cambiarEstado(Long id, Reserva.Estado estado) {
        Reserva reserva = reservas.bloquearPorId(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Reserva no encontrada"));
        if (estado == null || estado == Reserva.Estado.PENDIENTE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nuevo estado debe ser atendida o cancelada");
        if (reserva.getEstado() != Reserva.Estado.PENDIENTE)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Solo se pueden actualizar reservas pendientes");
        if (estado == Reserva.Estado.ATENDIDA) {
            LocalDate hoy = LocalDate.now();
            LocalDate solicitada = reserva.getFechaPrestamo() == null ? hoy : reserva.getFechaPrestamo();
            LocalDate inicio = solicitada.isBefore(hoy) ? hoy : solicitada;
            if (inicio.isAfter(hoy.plusDays(15))) inicio = hoy;
            var prestamo = prestamos.crear(reserva.getLibro().getId(), reserva.getUsuario().getId(), inicio,
                    "Préstamo aprobado desde reserva #" + reserva.getId());
            reserva.setPrestamo(prestamo);
        }
        reserva.setEstado(estado);
        return reservas.save(reserva);
    }
}
