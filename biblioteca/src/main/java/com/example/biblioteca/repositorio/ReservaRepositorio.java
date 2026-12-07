package com.example.biblioteca.repositorio;

import com.example.biblioteca.modelo.Reserva;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReservaRepositorio extends JpaRepository<Reserva, Long> {
    List<Reserva> findByLectorIdOrderByFechaReservaDesc(Long lectorId);

    List<Reserva> findByEstadoInOrderByFechaReservaAsc(Collection<Reserva.Estado> estados);

    Optional<Reserva> findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(Long libroId, Reserva.Estado estado);

    Optional<Reserva> findFirstByLectorIdAndLibroIdAndEstado(Long lectorId, Long libroId, Reserva.Estado estado);

    boolean existsByLectorIdAndLibroIdAndEstadoIn(Long lectorId, Long libroId, Collection<Reserva.Estado> estados);

    long countByLectorIdAndEstadoIn(Long lectorId, Collection<Reserva.Estado> estados);

    long countByEstadoIn(Collection<Reserva.Estado> estados);

    long countByLibroIdAndEstadoIn(Long libroId, Collection<Reserva.Estado> estados);

    /** Reservas pendientes del mismo libro hechas antes que la indicada (para calcular la posición). */
    long countByLibroIdAndEstadoAndFechaReservaBefore(Long libroId, Reserva.Estado estado, LocalDateTime fecha);

    List<Reserva> findByEstadoAndFechaLimiteBefore(Reserva.Estado estado, LocalDate fecha);

    /** ¿Hay otros lectores (distintos al indicado) esperando este libro? */
    boolean existsByLibroIdAndEstadoAndLectorIdNot(Long libroId, Reserva.Estado estado, Long lectorId);

    boolean existsByLibroIdAndEstadoIn(Long libroId, Collection<Reserva.Estado> estados);

    boolean existsByLectorIdAndEstadoIn(Long lectorId, Collection<Reserva.Estado> estados);

    /** Reservas con ejemplar apartado, listas para entregar en mostrador (dni '' = todas). */
    @Query("select r from Reserva r where r.estado = com.example.biblioteca.modelo.Reserva.Estado.DISPONIBLE "
            + "and (:dni = '' or r.lector.dni = :dni) order by r.fechaLimite asc, r.id asc")
    List<Reserva> apartadas(@Param("dni") String dni);

    /**
     * Panel del administrador. q busca en el título del libro y en nombres, apellidos, código o DNI
     * del lector; solo se devuelven las reservas cuyo estado está en "estados".
     */
    String FILTRO = "r.estado in :estados and (:q = '' or lower(r.libro.titulo) like :q "
            + "  or lower(r.lector.nombres) like :q or lower(r.lector.apellidos) like :q "
            + "  or lower(r.lector.codigo) like :q or coalesce(r.lector.dni, '') like :q)";

    @Query(value = "select r from Reserva r where " + FILTRO,
            countQuery = "select count(r) from Reserva r where " + FILTRO)
    Page<Reserva> buscar(@Param("q") String q, @Param("estados") Collection<Reserva.Estado> estados,
                         Pageable pagina);

    void deleteByLibroId(Long libroId);
}
