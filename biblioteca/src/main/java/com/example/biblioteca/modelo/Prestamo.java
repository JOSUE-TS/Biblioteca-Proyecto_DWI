package com.example.biblioteca.modelo;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Entity
public class Prestamo {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private Libro libro;
    @ManyToOne(optional = false)
    private Usuario usuario;
    @Column(nullable = false)
    private LocalDate fechaPrestamo;
    @Column(nullable = false)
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

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Libro getLibro() { return libro; }
    public void setLibro(Libro libro) { this.libro = libro; }
    public Usuario getUsuario() { return usuario; }
    public void setUsuario(Usuario usuario) { this.usuario = usuario; }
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

    // ---- Datos calculados (se envían en el JSON, no se guardan en la base) ----

    /** El libro sigue prestado y ya pasó la fecha estimada de devolución. */
    public boolean isVencido() {
        return fechaDevolucion == null && fechaEstimada != null && fechaEstimada.isBefore(LocalDate.now());
    }

    /** Días de retraso: hasta hoy si sigue prestado, o hasta la devolución si ya volvió. */
    public long getDiasRetraso() {
        if (fechaEstimada == null) return 0;
        LocalDate hasta = fechaDevolucion != null ? fechaDevolucion : LocalDate.now();
        return Math.max(0, ChronoUnit.DAYS.between(fechaEstimada, hasta));
    }

    public boolean isMultaPendiente() {
        return multa != null && multa.signum() > 0 && !isMultaPagada();
    }

    /** ACTIVO, VENCIDO o DEVUELTO. */
    public String getEstado() {
        if (fechaDevolucion != null) return "DEVUELTO";
        return isVencido() ? "VENCIDO" : "ACTIVO";
    }
}
