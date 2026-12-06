package com.example.biblioteca.dto;

import com.example.biblioteca.modelo.Usuario;
import java.math.BigDecimal;

/** Datos del usuario que inició sesión y el estado de su cuenta. */
public record Perfil(
        Usuario usuario,
        long prestamosActivos,
        long prestamosVencidos,
        BigDecimal deudaPendiente,
        long reservasActivas,
        int limitePrestamos,
        boolean puedePedirPrestamos,
        String motivoBloqueo) { }
