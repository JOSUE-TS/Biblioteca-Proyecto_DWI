package com.example.biblioteca.dto;

import com.example.biblioteca.modelo.Usuario;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * Cuenta creada o editada por el administrador. clave es obligatoria al crear y opcional al editar.
 * dniLector identifica al lector que se enlaza (obligatorio para el rol LECTOR, se ignora para ADMIN).
 */
public record DatosCuenta(@Email @NotBlank String email,
                          String clave,
                          @NotNull Usuario.Rol rol,
                          String dniLector) { }
