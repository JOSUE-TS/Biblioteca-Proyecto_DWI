package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Autor;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AutorRepositorio extends JpaRepository<Autor, Long> {
    Optional<Autor> findByNombreIgnoreCase(String nombre);
    boolean existsByNombreIgnoreCaseAndIdNot(String nombre, Long id);

    @Query("select a from Autor a where :q = '' or lower(a.nombre) like :q order by a.nombre")
    List<Autor> buscar(@Param("q") String q);

    @Query("select a from Autor a where :q = '' or lower(a.nombre) like :q")
    Page<Autor> buscarPagina(@Param("q") String q, Pageable pagina);

    /** Filas [autorId, cantidad de libros] de los autores indicados que tienen al menos un libro. */
    @Query("select a.id, count(l) from Libro l join l.autores a where a.id in :ids group by a.id")
    List<Object[]> librosPorAutor(@Param("ids") Collection<Long> ids);

    /** Filas [autorId, cantidad de libros] de los autores que tienen al menos un libro. */
    @Query("select a.id, count(l) from Libro l join l.autores a group by a.id")
    List<Object[]> librosPorAutor();
}
