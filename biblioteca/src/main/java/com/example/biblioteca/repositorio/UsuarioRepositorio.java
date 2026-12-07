package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Usuario;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmail(String email);
    boolean existsByEmailAndIdNot(String email, Long id);
    long countByRol(Usuario.Rol rol);
    Optional<Usuario> findByLectorId(Long lectorId);
    boolean existsByLectorId(Long lectorId);
    boolean existsByLectorIdAndIdNot(Long lectorId, Long id);
    List<Usuario> findByLectorIdIn(Collection<Long> lectorIds);

    /** Búsqueda por correo, rol o datos del lector enlazado (nombres, apellidos, DNI, código). */
    @Query(value = "select u from Usuario u left join u.lector l where :q = '' or lower(u.email) like :q "
            + "or lower(cast(u.rol as string)) like :q or lower(coalesce(l.nombres, '')) like :q "
            + "or lower(coalesce(l.apellidos, '')) like :q or coalesce(l.dni, '') like :q "
            + "or lower(coalesce(l.codigo, '')) like :q",
            countQuery = "select count(u) from Usuario u left join u.lector l where :q = '' or lower(u.email) like :q "
            + "or lower(cast(u.rol as string)) like :q or lower(coalesce(l.nombres, '')) like :q "
            + "or lower(coalesce(l.apellidos, '')) like :q or coalesce(l.dni, '') like :q "
            + "or lower(coalesce(l.codigo, '')) like :q")
    Page<Usuario> buscar(@Param("q") String q, Pageable pagina);
}
