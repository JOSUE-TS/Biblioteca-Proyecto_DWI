package com.example.biblioteca.dto;

/** Libro con la cantidad de veces que fue prestado. */
public record LibroRanking(Long id, String titulo, String autor, Long prestamos) { }
