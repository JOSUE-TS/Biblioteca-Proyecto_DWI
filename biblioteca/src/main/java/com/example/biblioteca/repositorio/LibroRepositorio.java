package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Libro;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LibroRepositorio extends JpaRepository<Libro, Long> {
    // Las actualizaciones JPQL se realizan dentro de una transacción de préstamo.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Libro l set l.ejemplaresDisponibles = coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) - 1, l.disponible = case when coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) > 1 then true else false end where l.id = :id and coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) > 0")
    int ocupar(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Libro l set l.ejemplaresDisponibles = coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) + 1, l.disponible = true where l.id = :id")
    int liberar(@Param("id") Long id);

    long countByCategoriaId(Long categoriaId);

    /** Libros con portada antigua en disco (/uploads/portadas/...), para migrarla a MySQL. */
    List<Libro> findByPortadaUrlStartingWith(String prefijo);

    /** Catálogo paginado con búsqueda por texto, categoría (-1 = todas) y disponibilidad. */
    @Query(value = "select l from Libro l left join l.categoria c where "
            + "(:q = '' or lower(l.titulo) like :q or lower(l.autor) like :q "
            + "  or lower(coalesce(c.nombre, '')) like :q or lower(coalesce(l.isbn, '')) like :q) "
            + "and (:categoriaId < 0 or c.id = :categoriaId) "
            + "and (:estado = 'todos' or (:estado = 'disponibles' and l.disponible = true) "
            + "  or (:estado = 'prestados' and l.disponible = false))",
            countQuery = "select count(l) from Libro l left join l.categoria c where "
            + "(:q = '' or lower(l.titulo) like :q or lower(l.autor) like :q "
            + "  or lower(coalesce(c.nombre, '')) like :q or lower(coalesce(l.isbn, '')) like :q) "
            + "and (:categoriaId < 0 or c.id = :categoriaId) "
            + "and (:estado = 'todos' or (:estado = 'disponibles' and l.disponible = true) "
            + "  or (:estado = 'prestados' and l.disponible = false))")
    Page<Libro> buscar(@Param("q") String q, @Param("categoriaId") Long categoriaId,
                       @Param("estado") String estado, Pageable pagina);

    /** Fila única: [títulos, ejemplares totales, ejemplares disponibles]. */
    @Query("select count(l), "
            + "coalesce(sum(coalesce(l.ejemplaresTotales, 1)), 0), "
            + "coalesce(sum(coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end)), 0) "
            + "from Libro l")
    List<Object[]> totales();
}
