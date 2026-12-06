package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Reserva;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservaRepositorio extends JpaRepository<Reserva, Long> {
    List<Reserva> findByUsuarioIdOrderByFechaReservaDesc(Long usuarioId);

    List<Reserva> findByEstadoInOrderByFechaReservaAsc(Collection<Reserva.Estado> estados);

    Optional<Reserva> findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(Long libroId, Reserva.Estado estado);

    Optional<Reserva> findFirstByUsuarioIdAndLibroIdAndEstado(Long usuarioId, Long libroId, Reserva.Estado estado);

    boolean existsByUsuarioIdAndLibroIdAndEstadoIn(Long usuarioId, Long libroId, Collection<Reserva.Estado> estados);

    long countByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Reserva.Estado> estados);

    long countByEstadoIn(Collection<Reserva.Estado> estados);

    long countByLibroIdAndEstadoIn(Long libroId, Collection<Reserva.Estado> estados);

    /** Reservas pendientes del mismo libro hechas antes que la indicada (para calcular la posición). */
    long countByLibroIdAndEstadoAndFechaReservaBefore(Long libroId, Reserva.Estado estado, LocalDateTime fecha);

    List<Reserva> findByEstadoAndFechaLimiteBefore(Reserva.Estado estado, LocalDate fecha);

    boolean existsByLibroIdAndEstadoIn(Long libroId, Collection<Reserva.Estado> estados);

    boolean existsByUsuarioIdAndEstadoIn(Long usuarioId, Collection<Reserva.Estado> estados);

    void deleteByLibroId(Long libroId);

    void deleteByUsuarioId(Long usuarioId);
}
