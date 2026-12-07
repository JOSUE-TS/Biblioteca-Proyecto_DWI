package com.example.biblioteca.modelo;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Autor de uno o varios libros (relación muchos a muchos en la tabla libro_autor). */
@Entity
public class Autor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 150)
    @Column(nullable = false, unique = true, length = 150)
    private String nombre;

    /** Libros en los que figura. Solo lectura: lo calcula AutorServicio al listar. */
    @Transient
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long cantidadLibros;

    public Autor() { }

    public Autor(Long id, String nombre) {
        this.id = id;
        this.nombre = nombre;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getNombre() { return nombre; }
    public void setNombre(String nombre) { this.nombre = nombre; }
    public Long getCantidadLibros() { return cantidadLibros; }
    public void setCantidadLibros(Long cantidadLibros) { this.cantidadLibros = cantidadLibros; }
}
