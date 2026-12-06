package com.example.biblioteca.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** Respuesta paginada simple y estable para el frontend. */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long total, int totalPaginas) {
    public static <T> Pagina<T> de(Page<T> page) {
        return new Pagina<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
