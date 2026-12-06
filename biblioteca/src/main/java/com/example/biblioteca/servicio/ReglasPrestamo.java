package com.example.biblioteca.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Reglas de circulación configurables desde application.properties.
 * Se agrupan aquí para que préstamos, reservas y reportes usen los mismos valores.
 */
@Component
public class ReglasPrestamo {
    private final int maxPrestamosActivos;
    private final int plazoMaximoDias;
    private final BigDecimal multaPorDia;
    private final int diasRetencionReserva;
    private final int maxReservasActivas;

    public ReglasPrestamo(@Value("${biblioteca.prestamo.max-activos:3}") int maxPrestamosActivos,
                          @Value("${biblioteca.prestamo.plazo-maximo-dias:14}") int plazoMaximoDias,
                          @Value("${biblioteca.prestamo.multa-por-dia:1.00}") BigDecimal multaPorDia,
                          @Value("${biblioteca.reserva.dias-retencion:3}") int diasRetencionReserva,
                          @Value("${biblioteca.reserva.max-activas:3}") int maxReservasActivas) {
        this.maxPrestamosActivos = maxPrestamosActivos;
        this.plazoMaximoDias = plazoMaximoDias;
        this.multaPorDia = multaPorDia;
        this.diasRetencionReserva = diasRetencionReserva;
        this.maxReservasActivas = maxReservasActivas;
    }

    public int getMaxPrestamosActivos() { return maxPrestamosActivos; }
    public int getPlazoMaximoDias() { return plazoMaximoDias; }
    public BigDecimal getMultaPorDia() { return multaPorDia; }
    public int getDiasRetencionReserva() { return diasRetencionReserva; }
    public int getMaxReservasActivas() { return maxReservasActivas; }

    /** Último día permitido como fecha de devolución para un préstamo que empieza hoy. */
    public LocalDate fechaMaximaDevolucion(LocalDate desde) {
        return desde.plusDays(plazoMaximoDias);
    }

    /** Multa total para la cantidad de días de retraso indicada. */
    public BigDecimal multaPara(long diasRetraso) {
        if (diasRetraso <= 0) return BigDecimal.ZERO;
        return multaPorDia.multiply(BigDecimal.valueOf(diasRetraso));
    }
}
