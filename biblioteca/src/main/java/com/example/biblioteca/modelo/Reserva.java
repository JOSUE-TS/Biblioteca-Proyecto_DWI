package com.example.biblioteca.modelo;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

/**
 * Lista de espera de un libro sin ejemplares disponibles.
 * Cuando se devuelve un ejemplar, la reserva más antigua pasa a DISPONIBLE y el ejemplar
 * queda apartado para ese lector hasta fechaLimite. Se entrega en mostrador (pestaña "Por entregar").
 */
@Entity
public class Reserva {
    public enum Estado { PENDIENTE, DISPONIBLE, COMPLETADA, CANCELADA, EXPIRADA }

    /** Estados en los que la reserva sigue vigente. */
    public static final Set<Estado> ACTIVAS = EnumSet.of(Estado.PENDIENTE, Estado.DISPONIBLE);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false)
    private Libro libro;
    /** La columna se crea nullable para poder migrar las filas antiguas; el servicio siempre la llena. */
    @ManyToOne
    @JoinColumn(name = "lector_id")
    private Lector lector;
    @Column(nullable = false)
    private LocalDateTime fechaReserva;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Estado estado = Estado.PENDIENTE;
    /** Hasta cuándo se guarda el ejemplar apartado (solo en estado DISPONIBLE). */
    private LocalDate fechaLimite;
    /** Posición en la cola; se calcula al consultar, no se guarda. */
    @Transient
    private Integer posicion;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Libro getLibro() { return libro; }
    public void setLibro(Libro libro) { this.libro = libro; }
    public Lector getLector() { return lector; }
    public void setLector(Lector lector) { this.lector = lector; }
    public LocalDateTime getFechaReserva() { return fechaReserva; }
    public void setFechaReserva(LocalDateTime fechaReserva) { this.fechaReserva = fechaReserva; }
    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }
    public LocalDate getFechaLimite() { return fechaLimite; }
    public void setFechaLimite(LocalDate fechaLimite) { this.fechaLimite = fechaLimite; }
    public Integer getPosicion() { return posicion; }
    public void setPosicion(Integer posicion) { this.posicion = posicion; }

    public boolean isActiva() { return ACTIVAS.contains(estado); }
}
