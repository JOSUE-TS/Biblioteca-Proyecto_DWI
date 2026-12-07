package com.example.biblioteca.dto;

/** Totales del catálogo completo (independientes de la página que se muestre). */
public record ResumenCatalogo(long titulos, long ejemplares, long disponibles, long enPrestamo) { }
