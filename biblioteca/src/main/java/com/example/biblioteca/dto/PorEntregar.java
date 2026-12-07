package com.example.biblioteca.dto;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import java.util.List;

/**
 * Pestaña "Por entregar" del mostrador: solicitudes web POR_RECOGER y reservas con ejemplar apartado.
 * lector viene lleno cuando se buscó por DNI y el lector existe.
 */
public record PorEntregar(Lector lector, List<Prestamo> solicitudes, List<Reserva> reservas) { }
