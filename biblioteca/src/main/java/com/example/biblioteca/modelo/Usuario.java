package com.example.biblioteca.modelo;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

/**
 * Cuenta para iniciar sesión: correo, contraseña y rol. Los datos de la persona (nombre, DNI,
 * teléfono) están en {@link Lector}. Una cuenta LECTOR siempre está enlazada a un lector;
 * una cuenta ADMIN normalmente no.
 */
@Entity
public class Usuario {
    public enum Rol { ADMIN, LECTOR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Email
    @NotBlank
    @Column(unique = true, nullable = false)
    private String email;
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    @Column(nullable = false)
    private String clave;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Rol rol = Rol.LECTOR;

    /** Opcional: un lector puede existir sin cuenta, pero una cuenta apunta a un solo lector. */
    @OneToOne
    @JoinColumn(name = "lector_id", unique = true)
    private Lector lector;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getClave() { return clave; }
    public void setClave(String clave) { this.clave = clave; }
    public Rol getRol() { return rol; }
    public void setRol(Rol rol) { this.rol = rol; }
    public Lector getLector() { return lector; }
    public void setLector(Lector lector) { this.lector = lector; }
}
