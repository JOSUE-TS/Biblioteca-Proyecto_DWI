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
    // Suma un ejemplar a los disponibles sin pasar del total (antes podía superarlo).
    @Query("update Libro l set l.ejemplaresDisponibles = case "
            + "when coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) + 1 > coalesce(l.ejemplaresTotales, 1) "
            + "then coalesce(l.ejemplaresTotales, 1) "
            + "else coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) + 1 end, "
            + "l.disponible = true where l.id = :id")
    int liberar(@Param("id") Long id);

    long countByCategoriaId(Long categoriaId);

    /** Libros en los que figura el autor (para impedir eliminarlo). */
    long countByAutoresId(Long autorId);

    /** Libros con portada antigua en disco (/uploads/portadas/...), para migrarla a MySQL. */
    List<Libro> findByPortadaUrlStartingWith(String prefijo);

    /**
     * Catálogo paginado: texto (título, cualquiera de sus autores, categoría o ISBN), categoría (-1 = todas),
     * disponibilidad, autor (-1 = todos) y editorial exacta en minúsculas ('' = todas).
     */
    @Query(value = "select l from Libro l left join l.categoria c where "
            + "(:q = '' or lower(l.titulo) like :q or exists (select a.id from Libro l2 join l2.autores a where l2.id = l.id and lower(a.nombre) like :q) "
            + "  or lower(coalesce(c.nombre, '')) like :q or lower(coalesce(l.isbn, '')) like :q) "
            + "and (:categoriaId < 0 or c.id = :categoriaId) "
            + "and (:estado = 'todos' or (:estado = 'disponibles' and l.disponible = true) "
            + "  or (:estado = 'prestados' and l.disponible = false)) "
            + "and (:autorId < 0 or exists (select a2.id from Libro l3 join l3.autores a2 where l3.id = l.id and a2.id = :autorId)) "
            + "and (:editorial = '' or lower(trim(coalesce(l.editorial, ''))) = :editorial)",
            countQuery = "select count(l) from Libro l left join l.categoria c where "
            + "(:q = '' or lower(l.titulo) like :q or exists (select a.id from Libro l2 join l2.autores a where l2.id = l.id and lower(a.nombre) like :q) "
            + "  or lower(coalesce(c.nombre, '')) like :q or lower(coalesce(l.isbn, '')) like :q) "
            + "and (:categoriaId < 0 or c.id = :categoriaId) "
            + "and (:estado = 'todos' or (:estado = 'disponibles' and l.disponible = true) "
            + "  or (:estado = 'prestados' and l.disponible = false)) "
            + "and (:autorId < 0 or exists (select a2.id from Libro l3 join l3.autores a2 where l3.id = l.id and a2.id = :autorId)) "
            + "and (:editorial = '' or lower(trim(coalesce(l.editorial, ''))) = :editorial)")
    Page<Libro> buscar(@Param("q") String q, @Param("categoriaId") Long categoriaId,
                       @Param("estado") String estado, @Param("autorId") Long autorId,
                       @Param("editorial") String editorial, Pageable pagina);

    /** Editoriales distintas con su cantidad de libros: filas [nombre, cantidad]. */
    @Query("select trim(l.editorial), count(l) from Libro l where l.editorial is not null and trim(l.editorial) <> '' "
            + "group by trim(l.editorial) order by trim(l.editorial)")
    List<Object[]> editoriales();

    /** Cambia el nombre de una editorial en todos sus libros (sin distinguir mayúsculas). */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Libro l set l.editorial = :nuevo where lower(trim(l.editorial)) = :actual")
    int renombrarEditorial(@Param("actual") String actual, @Param("nuevo") String nuevo);

    /** Fila única: [títulos, ejemplares totales, ejemplares disponibles]. */
    @Query("select count(l), "
            + "coalesce(sum(coalesce(l.ejemplaresTotales, 1)), 0), "
            + "coalesce(sum(coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end)), 0) "
            + "from Libro l")
    List<Object[]> totales();
}
