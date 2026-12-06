package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Multa;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MultaRepositorio extends JpaRepository<Multa, Long> {
    Optional<Multa> findByPrestamo_Id(Long prestamoId);
    boolean existsByPrestamo_Id(Long prestamoId);
}
