package com.example.biblioteca.modelo;

import jakarta.persistence.*;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Cliente de la biblioteca: la persona que se lleva o reserva libros.
 * Puede existir sin cuenta web (registrado en mostrador); si tiene cuenta, la tabla usuario
 * apunta a él con usuario.lector_id.
 */
@Entity
public class Lector {
    public enum Estado { ACTIVO, SUSPENDIDO }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** LEC-XXXXXXXX. Lo genera el sistema y no se edita. */
    @Column(unique = true, nullable = false, length = 20)
    private String codigo;

    /**
     * Documento de identidad (8 dígitos). Obligatorio para lectores nuevos; solo puede faltar en
     * lectores migrados de cuentas antiguas, que no pueden pedir libros hasta registrarlo.
     */
    @Column(unique = true, length = 8)
    private String dni;

    @NotBlank
    @Size(max = 80)
    @Column(nullable = false, length = 80)
    private String nombres;

    @NotBlank
    @Size(max = 80)
    @Column(nullable = false, length = 80)
    private String apellidos;

    @Size(max = 20)
    @Column(length = 20)
    private String telefono;

    @Email
    @Size(max = 120)
    @Column(length = 120)
    private String correo;

    /** varchar y no enum de MySQL, para poder agregar estados sin alterar la columna a mano. */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, columnDefinition = "varchar(20)")
    private Estado estado = Estado.ACTIVO;

    /** Correo de la cuenta web enlazada, o null si no tiene. Lo completa LectorServicio. */
    @Transient
    private String cuenta;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getCodigo() { return codigo; }
    public void setCodigo(String codigo) { this.codigo = codigo; }
    public String getDni() { return dni; }
    public void setDni(String dni) { this.dni = dni; }
    public String getNombres() { return nombres; }
    public void setNombres(String nombres) { this.nombres = nombres; }
    public String getApellidos() { return apellidos; }
    public void setApellidos(String apellidos) { this.apellidos = apellidos; }
    public String getTelefono() { return telefono; }
    public void setTelefono(String telefono) { this.telefono = telefono; }
    public String getCorreo() { return correo; }
    public void setCorreo(String correo) { this.correo = correo; }
    public Estado getEstado() { return estado; }
    public void setEstado(Estado estado) { this.estado = estado; }
    public String getCuenta() { return cuenta; }
    public void setCuenta(String cuenta) { this.cuenta = cuenta; }

    public boolean isSuspendido() { return estado == Estado.SUSPENDIDO; }

    /** "Nombres Apellidos", para mensajes y reportes. */
    public String getNombreCompleto() { return nombres + " " + apellidos; }
}
