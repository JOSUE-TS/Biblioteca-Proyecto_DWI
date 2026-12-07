package com.example.biblioteca.dto;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Usuario;
import java.math.BigDecimal;

/**
 * Cuenta que inició sesión, el lector enlazado (null para un administrador sin lector) y el estado
 * de sus préstamos. prestamosActivos incluye las solicitudes por recoger: ambas cuentan para el límite.
 */
public record Perfil(
        Usuario usuario,
        Lector lector,
        long prestamosActivos,
        long prestamosVencidos,
        BigDecimal deudaPendiente,
        long reservasActivas,
        long porRecoger,
        int limitePrestamos,
        boolean puedePedirPrestamos,
        String motivoBloqueo) { }
