package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Lector;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LectorRepositorio extends JpaRepository<Lector, Long> {
    Optional<Lector> findByDni(String dni);
    boolean existsByDni(String dni);
    boolean existsByDniAndIdNot(String dni, Long id);
    boolean existsByCodigo(String codigo);
    long countByEstado(Lector.Estado estado);

    /** Búsqueda por nombres, apellidos, DNI, código o correo; estado null = todos. */
    @Query(value = "select l from Lector l where (:q = '' or lower(l.nombres) like :q "
            + "or lower(l.apellidos) like :q or lower(concat(l.nombres, ' ', l.apellidos)) like :q "
            + "or coalesce(l.dni, '') like :q or lower(l.codigo) like :q or lower(coalesce(l.correo, '')) like :q) "
            + "and (:estado is null or l.estado = :estado)",
            countQuery = "select count(l) from Lector l where (:q = '' or lower(l.nombres) like :q "
            + "or lower(l.apellidos) like :q or lower(concat(l.nombres, ' ', l.apellidos)) like :q "
            + "or coalesce(l.dni, '') like :q or lower(l.codigo) like :q or lower(coalesce(l.correo, '')) like :q) "
            + "and (:estado is null or l.estado = :estado)")
    Page<Lector> buscar(@Param("q") String q, @Param("estado") Lector.Estado estado, Pageable pagina);
}
