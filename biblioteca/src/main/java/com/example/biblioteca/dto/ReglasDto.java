package com.example.biblioteca.dto;

import java.math.BigDecimal;

/** Reglas vigentes que el frontend necesita para validar fechas y mostrar avisos. */
public record ReglasDto(int maxPrestamosActivos, int plazoMaximoDias, BigDecimal multaPorDia,
                        int diasRetencionReserva, int maxReservasActivas,
                        int maxRenovaciones, int diasAviso, int diasRecojo) { }
