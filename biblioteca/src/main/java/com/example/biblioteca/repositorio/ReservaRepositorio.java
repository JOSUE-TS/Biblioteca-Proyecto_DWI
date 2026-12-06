package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Reserva;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservaRepositorio extends JpaRepository<Reserva, Long> {
    boolean existsByLibro_Id(Long libroId);
    boolean existsByUsuario_Id(Long usuarioId);
    boolean existsByLibro_IdAndUsuario_IdAndEstado(Long libroId, Long usuarioId, Reserva.Estado estado);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Reserva r where r.id = :id")
    java.util.Optional<Reserva> bloquearPorId(@org.springframework.data.repository.query.Param("id") Long id);
    boolean existsByPrestamo_Id(Long prestamoId);
    List<Reserva> findByUsuario_IdOrderByFechaSolicitudDesc(Long usuarioId);
}
