package com.example.biblioteca.dto;

import java.math.BigDecimal;

/** Lector con multas pendientes de pago. */
public record LectorDeudor(Long id, String nombre, String apellido, String codigo, String email,
                           BigDecimal deuda, Long prestamosConMulta) { }
