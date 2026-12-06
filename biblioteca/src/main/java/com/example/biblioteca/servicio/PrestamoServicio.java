package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.MultaRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PrestamoServicio {
    private static final long PLAZO_MAXIMO_DIAS = 15;
    private final PrestamoRepositorio prestamos;
    private final LibroRepositorio libros;
    private final UsuarioRepositorio usuarios;
    private final MultaServicio multas;
    private final MultaRepositorio multasRepositorio;
    private final ReservaRepositorio reservasRepositorio;

    public PrestamoServicio(PrestamoRepositorio prestamos, LibroRepositorio libros,
                            UsuarioRepositorio usuarios, MultaServicio multas,
                            MultaRepositorio multasRepositorio, ReservaRepositorio reservasRepositorio) {
        this.prestamos = prestamos;
        this.libros = libros;
        this.usuarios = usuarios;
        this.multas = multas;
        this.multasRepositorio = multasRepositorio;
        this.reservasRepositorio = reservasRepositorio;
    }

    public List<Prestamo> listar() { return prestamos.findAll(); }
    public List<Prestamo> listarPorUsuario(Long usuarioId) {
        return prestamos.buscarPorUsuario(usuarioId);
    }

    public Prestamo obtener(Long id) {
        return prestamos.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Préstamo no encontrado"));
    }

    @Transactional
    public Prestamo crear(Long libroId, Long usuarioId, LocalDate fechaPrestamo, String observacion) {
        LocalDate hoy = LocalDate.now();
        if (fechaPrestamo == null || fechaPrestamo.isBefore(hoy)
                || fechaPrestamo.isAfter(hoy.plusDays(PLAZO_MAXIMO_DIAS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La fecha del préstamo debe ser entre hoy y los próximos 15 días");
        }
        var usuario = usuarios.findById(usuarioId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        if (libros.ocupar(libroId) != 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Libro no disponible o inexistente");
        }
        Prestamo prestamo = new Prestamo();
        prestamo.setUsuario(usuario);
        prestamo.setLibro(libros.findById(libroId).orElseThrow());
        prestamo.setFechaPrestamo(fechaPrestamo);
        prestamo.setFechaEstimada(fechaPrestamo.plusDays(PLAZO_MAXIMO_DIAS));
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    @Transactional
    public Prestamo actualizar(Long id, LocalDate fechaEstimada, String observacion) {
        Prestamo prestamo = obtener(id);
        if (prestamo.getFechaDevolucion() != null)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede modificar un préstamo devuelto");
        if (fechaEstimada == null
                || !fechaEstimada.equals(prestamo.getFechaPrestamo().plusDays(PLAZO_MAXIMO_DIAS))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La devolución debe ser exactamente 15 días después de la fecha del préstamo");
        }
        prestamo.setFechaEstimada(fechaEstimada);
        prestamo.setObservacion(observacion);
        return prestamos.save(prestamo);
    }

    @Transactional
    public Prestamo devolver(Long id) {
        Prestamo prestamo = obtener(id);
        if (prestamo.getFechaDevolucion() != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El libro ya fue devuelto");
        }
        prestamo.setFechaDevolucion(LocalDate.now());
        libros.liberar(prestamo.getLibro().getId());
        multas.emitirSiCorresponde(prestamo, prestamo.getFechaDevolucion());
        return prestamos.save(prestamo);
    }

    @Transactional
    public void eliminar(Long id) {
        Prestamo prestamo = obtener(id);
        if (multasRepositorio.existsByPrestamo_Id(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar el préstamo porque conserva una multa o pago asociado");
        if (reservasRepositorio.existsByPrestamo_Id(id))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "No se puede eliminar un préstamo generado desde una reserva");
        if (prestamo.getFechaDevolucion() == null) {
            libros.liberar(prestamo.getLibro().getId());
        }
        prestamos.delete(prestamo);
    }

}
