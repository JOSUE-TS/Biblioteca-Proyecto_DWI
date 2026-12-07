package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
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
    private final LectorRepositorio lectores;
    private final ReglasPrestamo reglas;

    public ValidadorLector(PrestamoRepositorio prestamos, LectorRepositorio lectores, ReglasPrestamo reglas) {
        this.prestamos = prestamos;
        this.lectores = lectores;
        this.reglas = reglas;
    }

    /**
     * Devuelve el motivo por el que el lector no puede pedir ni reservar libros, o null si puede.
     * No incluye el límite de préstamos (ver {@link #motivoLimite}).
     */
    public String motivoBloqueo(Long lectorId) {
        var lector = lectores.findById(lectorId);
        if (lector.isPresent() && lector.get().getEstado() == Lector.Estado.SUSPENDIDO) {
            return "El lector está suspendido: no puede pedir ni reservar libros. Consulte en mostrador.";
        }
        // Sin DNI no se puede saber si la persona ya está registrada: no se le presta.
        if (lector.isPresent() && (lector.get().getDni() == null || lector.get().getDni().isBlank())) {
            return "Debe registrar su DNI en \"Mi perfil\" antes de pedir o reservar libros.";
        }
        BigDecimal deuda = prestamos.deudaDeLector(lectorId);
        if (deuda != null && deuda.signum() > 0) {
            return "Tiene multas pendientes por S/ " + deuda.setScale(2, RoundingMode.HALF_UP)
                    + ". Debe pagarlas antes de pedir otro libro.";
        }
        long vencidos = prestamos.countByLectorIdAndEtapaAndFechaEstimadaBefore(
                lectorId, Prestamo.Etapa.ACTIVO, LocalDate.now());
        if (vencidos > 0) {
            return vencidos == 1
                    ? "Tiene un préstamo vencido. Debe devolverlo antes de pedir otro libro."
                    : "Tiene " + vencidos + " préstamos vencidos. Debe devolverlos antes de pedir otro libro.";
        }
        return null;
    }

    /**
     * Motivo si el lector ya alcanzó el máximo de préstamos, o null si tiene cupo.
     * Cuentan los préstamos en curso y las solicitudes por recoger.
     */
    public String motivoLimite(Long lectorId) {
        long vigentes = prestamos.countByLectorIdAndEtapaIn(lectorId, Prestamo.VIGENTES);
        if (vigentes >= reglas.getMaxPrestamosActivos()) {
            return "Alcanzó el límite de " + reglas.getMaxPrestamosActivos()
                    + " préstamos (en curso o por recoger). Devuelva o cancele uno para pedir otro.";
        }
        return null;
    }

    /** Lanza 400 si el lector está suspendido, sin DNI, con multas o con préstamos vencidos. */
    public void verificarSinDeudas(Long lectorId) {
        String motivo = motivoBloqueo(lectorId);
        if (motivo != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, motivo);
    }

    /** Lanza 400 si el lector no puede recibir un préstamo nuevo. */
    public void verificarPuedePedir(Long lectorId) {
        verificarSinDeudas(lectorId);
        String limite = motivoLimite(lectorId);
        if (limite != null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, limite);
    }
}
