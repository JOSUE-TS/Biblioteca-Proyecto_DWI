package com.example.biblioteca.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Registro web de un lector. Si ya existe un lector con ese DNI y sin cuenta (registrado en
 * mostrador), la cuenta se enlaza a él; si no, se crea el lector.
 */
public record DatosRegistro(@NotBlank @Size(max = 80) String nombres,
                            @NotBlank @Size(max = 80) String apellidos,
                            @NotBlank(message = "El DNI es obligatorio")
                            @Pattern(regexp = "\\d{8}", message = "El DNI debe tener 8 dígitos") String dni,
                            @Size(max = 20) String telefono,
                            @Email @NotBlank String email,
                            @NotBlank @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres")
                            String clave) { }
