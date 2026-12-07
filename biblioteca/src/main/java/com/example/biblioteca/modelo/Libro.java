package com.example.biblioteca.modelo;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import org.hibernate.annotations.BatchSize;

@Entity
public class Libro {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Column(nullable = false)
    private String titulo;
    /**
     * Uno o más autores (tabla libro_autor). Se carga junto con el libro porque el catálogo, los
     * préstamos y las reservas siempre muestran los autores; BatchSize evita una consulta por libro.
     */
    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(name = "libro_autor",
            joinColumns = @JoinColumn(name = "libro_id"),
            inverseJoinColumns = @JoinColumn(name = "autor_id"))
    @OrderBy("nombre ASC")
    @BatchSize(size = 50)
    private Set<Autor> autores = new LinkedHashSet<>();
    private String editorial;
    @Column(unique = true)
    private String isbn;
    private Integer anioPublicacion;
    private boolean disponible = true;
    @Column(name = "ejemplares_totales")
    private Integer ejemplaresTotales;
    @Column(name = "ejemplares_disponibles")
    private Integer ejemplaresDisponibles;
    /**
     * URL pública de la portada guardada en la tabla "portada" (/libros/{id}/portada?v=...),
     * o null si no tiene. Solo lectura en el JSON: la cambia PortadaServicio, nunca el cliente.
     */
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    @Column(name = "portada_url", length = 500)
    private String portadaUrl;

    @ManyToOne
    @JoinColumn(name = "categoria_id")
    private Categoria categoria;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitulo() { return titulo; }
    public void setTitulo(String titulo) { this.titulo = titulo; }
    public Set<Autor> getAutores() { return autores; }
    public void setAutores(Set<Autor> autores) { this.autores = autores == null ? new LinkedHashSet<>() : autores; }
    /** "Autor A, Autor B": se envía en el JSON para mostrar los autores sin recorrer la lista. */
    @JsonProperty(value = "autoresTexto", access = JsonProperty.Access.READ_ONLY)
    public String getAutoresTexto() {
        return autores.stream().map(Autor::getNombre).collect(Collectors.joining(", "));
    }
    public String getEditorial() { return editorial; }
    public void setEditorial(String editorial) { this.editorial = editorial; }
    public String getIsbn() { return isbn; }
    public void setIsbn(String isbn) { this.isbn = isbn; }
    public Integer getAnioPublicacion() { return anioPublicacion; }
    public void setAnioPublicacion(Integer anioPublicacion) { this.anioPublicacion = anioPublicacion; }
    public String getPortadaUrl() { return portadaUrl; }
    public void setPortadaUrl(String portadaUrl) { this.portadaUrl = portadaUrl; }
    /** Se envía en el JSON como "tienePortada" para que Angular sepa si debe mostrar la imagen. */
    @JsonProperty(value = "tienePortada", access = JsonProperty.Access.READ_ONLY)
    public boolean tienePortada() { return portadaUrl != null; }
    public boolean isDisponible() { return disponible; }
    public void setDisponible(boolean disponible) { this.disponible = disponible; }
    public int getEjemplaresTotales() { return ejemplaresTotales == null ? 1 : ejemplaresTotales; }
    public void setEjemplaresTotales(Integer ejemplaresTotales) { this.ejemplaresTotales = ejemplaresTotales; }
    public int getEjemplaresDisponibles() {
        return ejemplaresDisponibles == null ? (disponible ? 1 : 0) : ejemplaresDisponibles;
    }
    public void setEjemplaresDisponibles(Integer ejemplaresDisponibles) { this.ejemplaresDisponibles = ejemplaresDisponibles; }
    public Categoria getCategoria() { return categoria; }
    public void setCategoria(Categoria categoria) { this.categoria = categoria; }
}
