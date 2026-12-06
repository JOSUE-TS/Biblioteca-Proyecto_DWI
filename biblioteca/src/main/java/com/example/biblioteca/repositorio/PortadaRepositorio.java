package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Portada;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PortadaRepositorio extends JpaRepository<Portada, Long> {

    Optional<Portada> findByLibroId(Long libroId);

    /** Borra la portada sin cargar los bytes en memoria. */
    @Modifying(flushAutomatically = true)
    @Query("delete from Portada p where p.libro.id = :libroId")
    int eliminarPorLibro(@Param("libroId") Long libroId);
}
