package com.example.biblioteca.modelo;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.Set;

/**
 * Préstamo de un ejemplar a un lector.
 *
 * Flujo web: el lector lo solicita (POR_RECOGER, el ejemplar queda apartado) y tiene
 * biblioteca.prestamo.dias-recojo días para retirarlo en mostrador. Al entregarlo pasa a ACTIVO:
 * fechaPrestamo = día de entrega y fechaEstimada = entrega + diasPrestamo. Si no lo retira a tiempo
 * pasa a EXPIRADO; si el lector lo anula, a CANCELADO. En ambos casos el ejemplar se libera.
 * Los préstamos registrados directamente en mostrador nacen ACTIVO.
 */
@Entity
public class Prestamo {
    public enum Etapa { POR_RECOGER, ACTIVO, DEVUELTO, CANCELADO, EXPIRADO }

    /** Etapas que ocupan un ejemplar y cuentan para el límite de préstamos del lector. */
    public static final Set<Etapa> VIGENTES = EnumSet.of(Etapa.POR_RECOGER, Etapa.ACTIVO);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private Libro libro;
    /** La columna se crea nullable para poder migrar las filas antiguas; el servicio siempre la llena. */
    @ManyToOne
    @JoinColumn(name = "lector_id")
    private Lector lector;

    /** Columna "estado" (varchar). Las filas anteriores a este campo las completa la migración. */
    @Enumerated(EnumType.STRING)
    @Column(name = "estado", length = 20, columnDefinition = "varchar(20)")
    private Etapa etapa;

    /** Día en que el lector lo pidió desde la web (null en préstamos de mostrador antiguos). */
    private LocalDate fechaSolicitud;
    /** Días de préstamo elegidos por el lector; se aplican al entregarlo. */
    private Integer diasPrestamo;
    /** Último día para retirarlo en mostrador (solo POR_RECOGER). */
    private LocalDate fechaLimiteRecojo;

    /** Día de entrega. Null mientras está POR_RECOGER o si nunca se entregó. */
    private LocalDate fechaPrestamo;
    /** Fecha de devolución acordada. Null mientras no se entrega. */
    private LocalDate fechaEstimada;
    private LocalDate fechaDevolucion;
    private String observacion;

    /** Multa calculada al registrar la devolución (null o 0 si se devolvió a tiempo). */
    @Column(precision = 10, scale = 2)
    private BigDecimal multa;
    /** Se deja como Boolean para que las filas antiguas (null) se lean como "no pagada". */
    @Column(name = "multa_pagada")
    private Boolean multaPagada;
    private LocalDate fechaPagoMulta;
    /** Veces que se extendió la fecha de devolución. Integer para que las filas antiguas (null) cuenten 0. */
    private Integer renovaciones;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Libro getLibro() { return libro; }
    public void setLibro(Libro libro) { this.libro = libro; }
    public Lector getLector() { return lector; }
    public void setLector(Lector lector) { this.lector = lector; }
    /** Etapa guardada; si falta (fila antigua sin migrar) se deduce de la fecha de devolución. */
    public Etapa getEtapa() {
        if (etapa != null) return etapa;
        return fechaDevolucion != null ? Etapa.DEVUELTO : Etapa.ACTIVO;
    }
    public void setEtapa(Etapa etapa) { this.etapa = etapa; }
    public LocalDate getFechaSolicitud() { return fechaSolicitud; }
    public void setFechaSolicitud(LocalDate fechaSolicitud) { this.fechaSolicitud = fechaSolicitud; }
    public Integer getDiasPrestamo() { return diasPrestamo; }
    public void setDiasPrestamo(Integer diasPrestamo) { this.diasPrestamo = diasPrestamo; }
    public LocalDate getFechaLimiteRecojo() { return fechaLimiteRecojo; }
    public void setFechaLimiteRecojo(LocalDate fechaLimiteRecojo) { this.fechaLimiteRecojo = fechaLimiteRecojo; }
    public LocalDate getFechaPrestamo() { return fechaPrestamo; }
    public void setFechaPrestamo(LocalDate fechaPrestamo) { this.fechaPrestamo = fechaPrestamo; }
    public LocalDate getFechaEstimada() { return fechaEstimada; }
    public void setFechaEstimada(LocalDate fechaEstimada) { this.fechaEstimada = fechaEstimada; }
    public LocalDate getFechaDevolucion() { return fechaDevolucion; }
    public void setFechaDevolucion(LocalDate fechaDevolucion) { this.fechaDevolucion = fechaDevolucion; }
    public String getObservacion() { return observacion; }
    public void setObservacion(String observacion) { this.observacion = observacion; }
    public BigDecimal getMulta() { return multa; }
    public void setMulta(BigDecimal multa) { this.multa = multa; }
    public boolean isMultaPagada() { return Boolean.TRUE.equals(multaPagada); }
    public void setMultaPagada(Boolean multaPagada) { this.multaPagada = multaPagada; }
    public LocalDate getFechaPagoMulta() { return fechaPagoMulta; }
    public void setFechaPagoMulta(LocalDate fechaPagoMulta) { this.fechaPagoMulta = fechaPagoMulta; }
    public int getRenovaciones() { return renovaciones == null ? 0 : renovaciones; }
    public void setRenovaciones(Integer renovaciones) { this.renovaciones = renovaciones; }

    // ---- Datos calculados (se envían en el JSON, no se guardan en la base) ----

    /** El libro está en manos del lector (entregado y sin devolver). */
    public boolean isActivo() { return getEtapa() == Etapa.ACTIVO; }

    /** Solicitud web esperando que el lector la retire en mostrador. */
    public boolean isPorRecoger() { return getEtapa() == Etapa.POR_RECOGER; }

    /**
     * Días que faltan para la fecha de devolución (0 = vence hoy, negativo = vencido),
     * o null si no está activo. Angular lo compara con diasAviso para resaltar los que están por vencer.
     */
    public Long getDiasParaVencer() {
        if (!isActivo() || fechaEstimada == null) return null;
        return ChronoUnit.DAYS.between(LocalDate.now(), fechaEstimada);
    }

    /** El libro sigue prestado y ya pasó la fecha estimada de devolución. */
    public boolean isVencido() {
        return isActivo() && fechaEstimada != null && fechaEstimada.isBefore(LocalDate.now());
    }

    /**
     * Días de retraso: hasta hoy si sigue prestado, o hasta la devolución si ya volvió.
     * Las solicitudes por recoger, canceladas o expiradas nunca generan retraso ni multa.
     */
    public long getDiasRetraso() {
        if (fechaEstimada == null) return 0;
        LocalDate hasta;
        if (isActivo()) hasta = LocalDate.now();
        else if (getEtapa() == Etapa.DEVUELTO && fechaDevolucion != null) hasta = fechaDevolucion;
        else return 0;
        return Math.max(0, ChronoUnit.DAYS.between(fechaEstimada, hasta));
    }

    public boolean isMultaPendiente() {
        return multa != null && multa.signum() > 0 && !isMultaPagada();
    }

    /** POR_RECOGER, ACTIVO, VENCIDO, DEVUELTO, CANCELADO o EXPIRADO. */
    public String getEstado() {
        if (isVencido()) return "VENCIDO";
        return getEtapa().name();
    }
}
