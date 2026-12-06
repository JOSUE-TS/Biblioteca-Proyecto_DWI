package com.example.biblioteca.repositorio;

import com.example.biblioteca.dto.LectorDeudor;
import com.example.biblioteca.dto.LibroRanking;
import com.example.biblioteca.modelo.Prestamo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PrestamoRepositorio extends JpaRepository<Prestamo, Long> {
    @Query("select p from Prestamo p where p.usuario.id = :usuarioId order by p.fechaPrestamo desc, p.id desc")
    List<Prestamo> buscarPorUsuario(@Param("usuarioId") Long usuarioId);

    // ---- Reglas de préstamo ----
    long countByUsuarioIdAndFechaDevolucionIsNull(Long usuarioId);

    boolean existsByUsuarioIdAndFechaDevolucionIsNullAndFechaEstimadaBefore(Long usuarioId, LocalDate hoy);

    long countByUsuarioIdAndFechaDevolucionIsNullAndFechaEstimadaBefore(Long usuarioId, LocalDate hoy);

    boolean existsByUsuarioIdAndLibroIdAndFechaDevolucionIsNull(Long usuarioId, Long libroId);

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p where p.usuario.id = :usuarioId "
            + "and p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)")
    BigDecimal deudaDeUsuario(@Param("usuarioId") Long usuarioId);

    // ---- Validaciones antes de eliminar ----
    long countByLibroId(Long libroId);

    long countByUsuarioId(Long usuarioId);

    // ---- Búsqueda paginada para el panel de administración ----
    @Query(value = "select p from Prestamo p where "
            + "(:q = '' or lower(p.libro.titulo) like :q or lower(p.libro.autor) like :q "
            + "  or lower(p.usuario.nombre) like :q or lower(p.usuario.apellido) like :q "
            + "  or lower(p.usuario.codigo) like :q or lower(p.usuario.email) like :q) and "
            + "(:estado = 'TODOS' "
            + "  or (:estado = 'ACTIVOS' and p.fechaDevolucion is null and p.fechaEstimada >= :hoy) "
            + "  or (:estado = 'VENCIDOS' and p.fechaDevolucion is null and p.fechaEstimada < :hoy) "
            + "  or (:estado = 'DEVUELTOS' and p.fechaDevolucion is not null) "
            + "  or (:estado = 'MULTAS' and p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)))",
            countQuery = "select count(p) from Prestamo p where "
            + "(:q = '' or lower(p.libro.titulo) like :q or lower(p.libro.autor) like :q "
            + "  or lower(p.usuario.nombre) like :q or lower(p.usuario.apellido) like :q "
            + "  or lower(p.usuario.codigo) like :q or lower(p.usuario.email) like :q) and "
            + "(:estado = 'TODOS' "
            + "  or (:estado = 'ACTIVOS' and p.fechaDevolucion is null and p.fechaEstimada >= :hoy) "
            + "  or (:estado = 'VENCIDOS' and p.fechaDevolucion is null and p.fechaEstimada < :hoy) "
            + "  or (:estado = 'DEVUELTOS' and p.fechaDevolucion is not null) "
            + "  or (:estado = 'MULTAS' and p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)))")
    Page<Prestamo> buscar(@Param("q") String q, @Param("estado") String estado,
                          @Param("hoy") LocalDate hoy, Pageable pagina);

    // ---- Indicadores y reportes ----
    long countByFechaDevolucionIsNull();

    long countByFechaDevolucionIsNullAndFechaEstimadaBefore(LocalDate hoy);

    long countByFechaDevolucionIsNotNull();

    long countByFechaPrestamoGreaterThanEqual(LocalDate desde);

    List<Prestamo> findByFechaDevolucionIsNullAndFechaEstimadaBeforeOrderByFechaEstimadaAsc(LocalDate hoy);

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p "
            + "where p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)")
    BigDecimal totalMultasPendientes();

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p where p.multa > 0 and p.multaPagada = true")
    BigDecimal totalMultasCobradas();

    @Query("select new com.example.biblioteca.dto.LibroRanking(p.libro.id, p.libro.titulo, p.libro.autor, count(p)) "
            + "from Prestamo p group by p.libro.id, p.libro.titulo, p.libro.autor order by count(p) desc")
    List<LibroRanking> masPrestados(Pageable limite);

    @Query("select new com.example.biblioteca.dto.LectorDeudor(p.usuario.id, p.usuario.nombre, p.usuario.apellido, "
            + "p.usuario.codigo, p.usuario.email, sum(p.multa), count(p)) "
            + "from Prestamo p where p.multa > 0 and (p.multaPagada is null or p.multaPagada = false) "
            + "group by p.usuario.id, p.usuario.nombre, p.usuario.apellido, p.usuario.codigo, p.usuario.email "
            + "order by sum(p.multa) desc")
    List<LectorDeudor> deudores();
}
