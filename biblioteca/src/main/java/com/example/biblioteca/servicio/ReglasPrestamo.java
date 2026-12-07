package com.example.biblioteca.servicio;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final int maxRenovaciones;
    private final int diasAviso;
    private final int diasRecojo;

    @Autowired
    public ReglasPrestamo(@Value("${biblioteca.prestamo.max-activos:3}") int maxPrestamosActivos,
                          @Value("${biblioteca.prestamo.plazo-maximo-dias:14}") int plazoMaximoDias,
                          @Value("${biblioteca.prestamo.multa-por-dia:1.00}") BigDecimal multaPorDia,
                          @Value("${biblioteca.reserva.dias-retencion:3}") int diasRetencionReserva,
                          @Value("${biblioteca.reserva.max-activas:3}") int maxReservasActivas,
                          @Value("${biblioteca.prestamo.max-renovaciones:2}") int maxRenovaciones,
                          @Value("${biblioteca.prestamo.dias-aviso:2}") int diasAviso,
                          @Value("${biblioteca.prestamo.dias-recojo:2}") int diasRecojo) {
        this.maxPrestamosActivos = maxPrestamosActivos;
        this.plazoMaximoDias = plazoMaximoDias;
        this.multaPorDia = multaPorDia;
        this.diasRetencionReserva = diasRetencionReserva;
        this.maxReservasActivas = maxReservasActivas;
        this.maxRenovaciones = maxRenovaciones;
        this.diasAviso = diasAviso;
        this.diasRecojo = diasRecojo;
    }

    /** Reglas con los valores por defecto de renovaciones (2), aviso de vencimiento (2) y días para recoger (2). */
    public ReglasPrestamo(int maxPrestamosActivos, int plazoMaximoDias, BigDecimal multaPorDia,
                          int diasRetencionReserva, int maxReservasActivas) {
        this(maxPrestamosActivos, plazoMaximoDias, multaPorDia, diasRetencionReserva, maxReservasActivas, 2, 2, 2);
    }

    public int getMaxPrestamosActivos() { return maxPrestamosActivos; }
    public int getPlazoMaximoDias() { return plazoMaximoDias; }
    public BigDecimal getMultaPorDia() { return multaPorDia; }
    public int getDiasRetencionReserva() { return diasRetencionReserva; }
    public int getMaxReservasActivas() { return maxReservasActivas; }
    /** Veces que se puede renovar un mismo préstamo. */
    public int getMaxRenovaciones() { return maxRenovaciones; }
    /** Días de anticipación con que se avisa que un préstamo está por vencer. */
    public int getDiasAviso() { return diasAviso; }
    /** Días que tiene el lector para retirar en mostrador un préstamo pedido desde la web. */
    public int getDiasRecojo() { return diasRecojo; }

    /** Último día para recoger una solicitud hecha hoy. */
    public LocalDate fechaLimiteRecojo(LocalDate desde) {
        return desde.plusDays(diasRecojo);
    }

    /** Último día que cuenta como "por vencer" (hoy + días de aviso). */
    public LocalDate limiteAviso(LocalDate hoy) {
        return hoy.plusDays(diasAviso);
    }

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
