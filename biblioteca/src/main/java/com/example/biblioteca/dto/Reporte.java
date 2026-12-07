package com.example.biblioteca.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Panel de estadísticas para el administrador. */
public record Reporte(
        Indicadores indicadores,
        List<LibroRanking> masPrestados,
        List<PrestamoVencido> vencidos,
        List<LectorDeudor> deudores) {

    public record Indicadores(
            long titulos,
            long ejemplares,
            long ejemplaresDisponibles,
            long lectores,
            long prestamosActivos,
            long prestamosVencidos,
            long prestamosDelMes,
            long devoluciones,
            long reservasActivas,
            BigDecimal multasPendientes,
            BigDecimal multasCobradas) { }

    public record PrestamoVencido(
            Long prestamoId,
            String libro,
            String lector,
            String codigo,
            String email,
            LocalDate fechaEstimada,
            long diasRetraso,
            BigDecimal multaEstimada) { }
}
