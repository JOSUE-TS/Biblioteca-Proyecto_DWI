package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Comprueba si un lector puede llevarse o reservar libros.
 * Lo usan tanto los préstamos como las reservas para aplicar las mismas reglas.
 */
@Component
public class ValidadorLector {
    private final PrestamoRepositorio prestamos;
    private final UsuarioRepositorio usuarios;
    private final ReglasPrestamo reglas;

    public ValidadorLector(PrestamoRepositorio prestamos, UsuarioRepositorio usuarios, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.usuarios = usuarios;
        this.reglas = reglas;
    }

    /**
     * Devuelve el motivo por el que el lector no puede pedir libros, o null si puede.
     * No incluye el límite de préstamos activos (ver {@link #motivoLimite}).
     */
    public String motivoBloqueo(Long usuarioId) {
        // Sin DNI no se puede saber si la persona ya tiene otra cuenta: no se le presta.
        var usuario = usuarios.findById(usuarioId);
        if (usuario.isPresent() && usuario.get().getRol() == Usuario.Rol.LECTOR
                && (usuario.get().getDni() == null || usuario.get().getDni().isBlank())) {
            return "Debe registrar su DNI en \"Mi perfil\" antes de pedir o reservar libros.";
        }
        BigDecimal deuda = prestamos.deudaDeUsuario(usuarioId);
        if (deuda != null && deuda.signum() > 0) {
            return "Tiene multas pendientes por S/ " + deuda.setScale(2, RoundingMode.HALF_UP)
                    + ". Debe pagarlas antes de pedir otro libro.";
        }
        long vencidos = prestamos.countByUsuarioIdAndFechaDevolucionIsNullAndFechaEstimadaBefore(
                usuarioId, LocalDate.now());
        if (vencidos > 0) {
            return vencidos == 1
                    ? "Tiene un préstamo vencido. Debe devolverlo antes de pedir otro libro."
                    : "Tiene " + vencidos + " préstamos vencidos. Debe devolverlos antes de pedir otro libro.";
        }
        return null;
    }

    /** Motivo si el lector ya alcanzó el máximo de préstamos activos, o null si tiene cupo. */
    public String motivoLimite(Long usuarioId) {
        long activos = prestamos.countByUsuarioIdAndFechaDevolucionIsNull(usuarioId);
        if (activos >= reglas.getMaxPrestamosActivos()) {
            return "Alcanzó el límite de " + reglas.getMaxPrestamosActivos()
                    + " préstamos activos. Devuelva un libro para pedir otro.";
        }
        return null;
    }

    /** Lanza 400 si el lector tiene multas o préstamos vencidos. */
    public void verificarSinDeudas(Long usuarioId) {
        String motivo = motivoBloqueo(usuarioId);
        if (motivo != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, motivo);
    }

    /** Lanza 400 si el lector no puede recibir un préstamo nuevo. */
    public void verificarPuedePedir(Long usuarioId) {
        verificarSinDeudas(usuarioId);
        String limite = motivoLimite(usuarioId);
        if (limite != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, limite);
    }
}
