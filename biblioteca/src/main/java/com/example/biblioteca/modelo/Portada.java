package com.example.biblioteca.modelo;

import com.fasterxml.jackson.annotation.JsonIgnoreType;
import jakarta.persistence.Basic;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Imagen de portada de un libro guardada en MySQL (tabla "portada").
 * La relación va de Portada a Libro: Libro no conoce a Portada, así que listar el catálogo
 * nunca lee los bytes. @JsonIgnoreType evita que se serialice si alguien la devuelve por error.
 */
@Entity
@Table(name = "portada")
@JsonIgnoreType
public class Portada {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "libro_id", nullable = false, unique = true)
    private Libro libro;

    @Lob
    @Basic(fetch = FetchType.LAZY)
    @Column(nullable = false, columnDefinition = "LONGBLOB")
    private byte[] datos;

    /** image/jpeg, image/png o image/webp (se detecta por el contenido, no por la extensión). */
    @Column(name = "tipo_contenido", nullable = false, length = 20)
    private String tipoContenido;

    /** Tamaño en bytes. */
    @Column(nullable = false)
    private long tamano;

    @Column(name = "fecha_subida", nullable = false)
    private LocalDateTime fechaSubida;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Libro getLibro() { return libro; }
    public void setLibro(Libro libro) { this.libro = libro; }
    public byte[] getDatos() { return datos; }
    public void setDatos(byte[] datos) { this.datos = datos; }
    public String getTipoContenido() { return tipoContenido; }
    public void setTipoContenido(String tipoContenido) { this.tipoContenido = tipoContenido; }
    public long getTamano() { return tamano; }
    public void setTamano(long tamano) { this.tamano = tamano; }
    public LocalDateTime getFechaSubida() { return fechaSubida; }
    public void setFechaSubida(LocalDateTime fechaSubida) { this.fechaSubida = fechaSubida; }
}
