package com.example.biblioteca.dto;

import java.util.List;
import org.springframework.data.domain.Page;

/** Respuesta paginada simple y estable para el frontend. */
public record Pagina<T>(List<T> contenido, int pagina, int tamano, long total, int totalPaginas) {
    /** Máximo de elementos por página que aceptan los endpoints paginados. */
    public static final int TAMANO_MAXIMO = 50;

    /** Ajusta el tamaño pedido al rango 1..TAMANO_MAXIMO. */
    public static int tamanoValido(int tamano) {
        return Math.min(Math.max(tamano, 1), TAMANO_MAXIMO);
    }

    /** Texto de búsqueda como patrón LIKE en minúsculas ("%texto%"), o "" si no se busca nada. */
    public static String patron(String texto) {
        return texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(java.util.Locale.ROOT) + "%";
    }

    public static <T> Pagina<T> de(Page<T> page) {
        return new Pagina<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
