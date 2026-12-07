package com.example.biblioteca.repositorio;

import com.example.biblioteca.dto.LectorDeudor;
import com.example.biblioteca.modelo.Prestamo;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * "Vigentes" = POR_RECOGER o ACTIVO (ver {@link Prestamo#VIGENTES}): ocupan un ejemplar y cuentan
 * para el límite del lector. Las multas y los vencimientos solo aplican a los ACTIVO.
 */
public interface PrestamoRepositorio extends JpaRepository<Prestamo, Long> {
    @Query("select p from Prestamo p where p.lector.id = :lectorId order by p.id desc")
    List<Prestamo> buscarPorLector(@Param("lectorId") Long lectorId);

    /** Historial paginado del lector: préstamos en las etapas indicadas, con búsqueda por título. */
    @Query(value = "select p from Prestamo p where p.lector.id = :lectorId and p.etapa in :etapas "
            + "and (:q = '' or lower(p.libro.titulo) like :q)",
            countQuery = "select count(p) from Prestamo p where p.lector.id = :lectorId and p.etapa in :etapas "
            + "and (:q = '' or lower(p.libro.titulo) like :q)")
    Page<Prestamo> historialDeLector(@Param("lectorId") Long lectorId,
                                     @Param("etapas") Collection<Prestamo.Etapa> etapas,
                                     @Param("q") String q, Pageable pagina);

    // ---- Reglas de préstamo ----
    long countByLectorIdAndEtapaIn(Long lectorId, Collection<Prestamo.Etapa> etapas);

    long countByLectorIdAndEtapaAndFechaEstimadaBefore(Long lectorId, Prestamo.Etapa etapa, LocalDate hoy);

    boolean existsByLectorIdAndLibroIdAndEtapaIn(Long lectorId, Long libroId, Collection<Prestamo.Etapa> etapas);

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p where p.lector.id = :lectorId "
            + "and p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)")
    BigDecimal deudaDeLector(@Param("lectorId") Long lectorId);

    /** Ejemplares de un libro ocupados por préstamos (entregados o por recoger), para validar el inventario. */
    long countByLibroIdAndEtapaIn(Long libroId, Collection<Prestamo.Etapa> etapas);

    // ---- Retiro en mostrador ----
    List<Prestamo> findByEtapaAndFechaLimiteRecojoBefore(Prestamo.Etapa etapa, LocalDate fecha);

    @Query("select p from Prestamo p where p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.POR_RECOGER "
            + "and (:dni = '' or p.lector.dni = :dni) order by p.fechaLimiteRecojo asc, p.id asc")
    List<Prestamo> porRecoger(@Param("dni") String dni);

    // ---- Validaciones antes de eliminar ----
    long countByLibroId(Long libroId);

    long countByLectorId(Long lectorId);

    // ---- Búsqueda paginada para el panel de administración ----
    String FILTRO = "(:q = '' or lower(p.libro.titulo) like :q "
            + "  or exists (select a.id from Libro l2 join l2.autores a where l2.id = p.libro.id and lower(a.nombre) like :q) "
            + "  or lower(p.lector.nombres) like :q or lower(p.lector.apellidos) like :q "
            + "  or lower(p.lector.codigo) like :q or coalesce(p.lector.dni, '') like :q "
            + "  or lower(coalesce(p.lector.correo, '')) like :q) and "
            + "(:estado = 'TODOS' "
            + "  or (:estado = 'POR_RECOGER' and p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.POR_RECOGER) "
            + "  or (:estado = 'ACTIVOS' and p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.ACTIVO and p.fechaEstimada >= :hoy) "
            + "  or (:estado = 'VENCIDOS' and p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.ACTIVO and p.fechaEstimada < :hoy) "
            + "  or (:estado = 'POR_VENCER' and p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.ACTIVO "
            + "      and p.fechaEstimada >= :hoy and p.fechaEstimada <= :limite) "
            + "  or (:estado = 'DEVUELTOS' and p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.DEVUELTO) "
            + "  or (:estado = 'ANULADOS' and p.etapa in (com.example.biblioteca.modelo.Prestamo.Etapa.CANCELADO, "
            + "      com.example.biblioteca.modelo.Prestamo.Etapa.EXPIRADO)) "
            + "  or (:estado = 'MULTAS' and p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)) "
            + "  or (:estado = 'MULTAS_PAGADAS' and p.multa > 0 and p.multaPagada = true) "
            + "  or (:estado = 'CON_MULTA' and p.multa > 0)) "
            // Lector (-1 = todos) y rango de fechas del préstamo (o de la solicitud si aún no se entrega).
            + "and (:lectorId < 0 or p.lector.id = :lectorId) "
            + "and (:sinFecha = true or coalesce(p.fechaPrestamo, p.fechaSolicitud) between :desde and :hasta)";

    @Query(value = "select p from Prestamo p where " + FILTRO,
            countQuery = "select count(p) from Prestamo p where " + FILTRO)
    Page<Prestamo> buscar(@Param("q") String q, @Param("estado") String estado,
                          @Param("hoy") LocalDate hoy, @Param("limite") LocalDate limite,
                          @Param("lectorId") Long lectorId, @Param("sinFecha") boolean sinFecha,
                          @Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta, Pageable pagina);

    // ---- Indicadores y reportes ----
    long countByEtapa(Prestamo.Etapa etapa);

    long countByEtapaAndFechaEstimadaBefore(Prestamo.Etapa etapa, LocalDate hoy);

    long countByFechaPrestamoGreaterThanEqual(LocalDate desde);

    List<Prestamo> findByEtapaAndFechaEstimadaBeforeOrderByFechaEstimadaAsc(Prestamo.Etapa etapa, LocalDate hoy);

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p "
            + "where p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)")
    BigDecimal totalMultasPendientes();

    @Query("select coalesce(sum(p.multa), 0) from Prestamo p where p.multa > 0 and p.multaPagada = true")
    BigDecimal totalMultasCobradas();

    /** Filas [libroId, título, cantidad] de los libros más prestados (solo préstamos entregados). */
    @Query("select p.libro.id, p.libro.titulo, count(p) from Prestamo p "
            + "where p.etapa in (com.example.biblioteca.modelo.Prestamo.Etapa.ACTIVO, "
            + "com.example.biblioteca.modelo.Prestamo.Etapa.DEVUELTO) "
            + "group by p.libro.id, p.libro.titulo order by count(p) desc")
    List<Object[]> masPrestados(Pageable limite);

    // ---- Tablas paginadas de reportes ----
    /** Búsqueda en el título del libro o en nombres, apellidos, código o DNI del lector. */
    String FILTRO_REPORTE = "(:q = '' or lower(p.libro.titulo) like :q "
            + "  or lower(p.lector.nombres) like :q or lower(p.lector.apellidos) like :q "
            + "  or lower(p.lector.codigo) like :q or coalesce(p.lector.dni, '') like :q)";
    String VENCIDO = "p.etapa = com.example.biblioteca.modelo.Prestamo.Etapa.ACTIVO and p.fechaEstimada < :hoy";
    String MULTA_PENDIENTE = "p.multa > 0 and (p.multaPagada is null or p.multaPagada = false)";

    @Query(value = "select p from Prestamo p where " + VENCIDO + " and " + FILTRO_REPORTE,
            countQuery = "select count(p) from Prestamo p where " + VENCIDO + " and " + FILTRO_REPORTE)
    Page<Prestamo> vencidos(@Param("q") String q, @Param("hoy") LocalDate hoy, Pageable pagina);

    @Query(value = "select new com.example.biblioteca.dto.LectorDeudor(p.lector.id, p.lector.nombres, p.lector.apellidos, "
            + "p.lector.codigo, p.lector.correo, sum(p.multa), count(p)) "
            + "from Prestamo p where " + MULTA_PENDIENTE + " and " + FILTRO_REPORTE + " "
            + "group by p.lector.id, p.lector.nombres, p.lector.apellidos, p.lector.codigo, p.lector.correo "
            + "order by sum(p.multa) desc, p.lector.id",
            countQuery = "select count(distinct p.lector.id) from Prestamo p where " + MULTA_PENDIENTE
            + " and " + FILTRO_REPORTE)
    Page<LectorDeudor> deudores(@Param("q") String q, Pageable pagina);

    @Query("select new com.example.biblioteca.dto.LectorDeudor(p.lector.id, p.lector.nombres, p.lector.apellidos, "
            + "p.lector.codigo, p.lector.correo, sum(p.multa), count(p)) "
            + "from Prestamo p where p.multa > 0 and (p.multaPagada is null or p.multaPagada = false) "
            + "group by p.lector.id, p.lector.nombres, p.lector.apellidos, p.lector.codigo, p.lector.correo "
            + "order by sum(p.multa) desc")
    List<LectorDeudor> deudores();
}
