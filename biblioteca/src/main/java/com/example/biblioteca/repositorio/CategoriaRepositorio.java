package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Categoria;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoriaRepositorio extends JpaRepository<Categoria, Long> {
    /** Búsqueda por nombre (q = '' devuelve todas). */
    @Query("select c from Categoria c where :q = '' or lower(c.nombre) like :q")
    Page<Categoria> buscar(@Param("q") String q, Pageable pagina);
}
