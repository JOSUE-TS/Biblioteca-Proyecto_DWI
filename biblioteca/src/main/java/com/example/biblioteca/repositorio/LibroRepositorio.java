package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Libro;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;

public interface LibroRepositorio extends JpaRepository<Libro, Long> {
    Optional<Libro> findByIsbn(String isbn);
    boolean existsByCategoria_Id(Long categoriaId);
    boolean existsByAutorIgnoreCase(String autor);
    boolean existsByEditorialIgnoreCase(String editorial);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from Libro l where l.id = :id")
    Optional<Libro> bloquearPorId(@Param("id") Long id);

    @Query("select distinct l.autor from Libro l where l.autor is not null and trim(l.autor) <> '' order by l.autor")
    List<String> listarAutores();

    @Query("select distinct l.editorial from Libro l where l.editorial is not null and trim(l.editorial) <> '' order by l.editorial")
    List<String> listarEditoriales();

    List<Libro> findByAutorIgnoreCase(String autor);
    List<Libro> findByEditorialIgnoreCase(String editorial);

    // Las actualizaciones JPQL se realizan dentro de una transacción de préstamo.
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Libro l set l.ejemplaresDisponibles = coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) - 1, l.disponible = case when coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) > 1 then true else false end where l.id = :id and coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) > 0")
    int ocupar(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Libro l set l.ejemplaresDisponibles = coalesce(l.ejemplaresDisponibles, case when l.disponible = true then 1 else 0 end) + 1, l.disponible = true where l.id = :id")
    int liberar(@Param("id") Long id);
}
