package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Usuario;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UsuarioRepositorio extends JpaRepository<Usuario, Long> {
    Optional<Usuario> findByEmail(String email);
    boolean existsByCodigo(String codigo);
    boolean existsByEmailAndIdNot(String email, Long id);
    boolean existsByDni(String dni);
    boolean existsByDniAndIdNot(String dni, Long id);
    long countByRol(Usuario.Rol rol);

    @Query(value = "select u from Usuario u where :q = '' or lower(u.nombre) like :q "
            + "or lower(u.apellido) like :q or lower(u.email) like :q or lower(u.codigo) like :q "
            + "or coalesce(u.dni, '') like :q",
            countQuery = "select count(u) from Usuario u where :q = '' or lower(u.nombre) like :q "
            + "or lower(u.apellido) like :q or lower(u.email) like :q or lower(u.codigo) like :q "
            + "or coalesce(u.dni, '') like :q")
    Page<Usuario> buscar(@Param("q") String q, Pageable pagina);
}
