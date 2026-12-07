package com.example.biblioteca.servicio;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Migración de la base existente al modelo Lector / Autor / retiro en mostrador. Corre al arrancar,
 * antes que cualquier otro proceso de inicio, después de que Hibernate (ddl-auto=update) creó las
 * tablas y columnas nuevas. Cada paso revisa information_schema y solo hace algo si encuentra el
 * esquema antiguo, así que en los arranques siguientes (o en una base nueva) no hace nada.
 *
 * <ol>
 *   <li>Lectores: por cada usuario LECTOR (o cualquier usuario con préstamos o reservas) crea un
 *       lector con su código, DNI, nombre, apellido y correo, enlaza la cuenta y pasa sus préstamos
 *       y reservas al lector. Luego quita usuario_id de prestamo y reserva y los datos personales de
 *       usuario (ya copiados), porque eran NOT NULL e impedirían guardar filas nuevas.</li>
 *   <li>Préstamos: completa la columna estado (ACTIVO o DEVUELTO según la fecha de devolución) y
 *       permite fechas nulas, necesarias para las solicitudes POR_RECOGER.</li>
 *   <li>Autores: separa el texto de libro.autor (ver {@link AutorServicio#separarNombres}), crea cada
 *       autor una sola vez, enlaza los libros y quita la columna antigua.</li>
 * </ol>
 * Los datos se mueven dentro de una transacción; los cambios de estructura (ALTER TABLE) se hacen
 * después, solo si todos los datos quedaron migrados.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class MigracionDatos implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(MigracionDatos.class);
    private static final String AUTOR_DESCONOCIDO = "Autor desconocido";

    private final JdbcTemplate jdbc;
    private final TransactionTemplate tx;

    public MigracionDatos(JdbcTemplate jdbc, PlatformTransactionManager transacciones) {
        this.jdbc = jdbc;
        this.tx = new TransactionTemplate(transacciones);
    }

    @Override
    public void run(ApplicationArguments args) {
        migrarLectores();
        migrarEtapasDePrestamo();
        migrarAutores();
    }

    // ---- 1. Usuario → Lector ----

    void migrarLectores() {
        boolean usuarioAntiguo = columnaExiste("usuario", "nombre");
        if (usuarioAntiguo) {
            Integer creados = tx.execute(estado -> crearLectoresDesdeUsuarios());
            log.info("Migración: {} lector(es) creados a partir de las cuentas existentes", creados);
        }
        moverAlLector("prestamo");
        moverAlLector("reserva");
        if (usuarioAntiguo) {
            for (String columna : List.of("nombre", "apellido", "codigo", "dni")) {
                if (columnaExiste("usuario", columna)) {
                    jdbc.execute("alter table usuario drop column " + columna);
                }
            }
            log.info("Migración: la tabla usuario quedó solo con correo, contraseña, rol y lector");
        }
    }

    private int crearLectoresDesdeUsuarios() {
        List<Map<String, Object>> filas = jdbc.queryForList(
                // Solo se leen las columnas antiguas que existan: una versión vieja del programa con
                // ddl-auto=update puede haber vuelto a crear algunas (p. ej. nombre) sin las demás (dni).
                "select u.id, " + columnaOpcional("usuario", "nombre") + ", " + columnaOpcional("usuario", "apellido")
                        + ", " + columnaOpcional("usuario", "codigo") + ", " + columnaOpcional("usuario", "dni")
                        + ", u.email from usuario u "
                        + "where u.lector_id is null and (u.rol = 'LECTOR' "
                        + (columnaExiste("prestamo", "usuario_id")
                            ? "or exists (select 1 from prestamo p where p.usuario_id = u.id) " : "")
                        + (columnaExiste("reserva", "usuario_id")
                            ? "or exists (select 1 from reserva r where r.usuario_id = u.id) " : "")
                        + ") order by u.id");
        int creados = 0;
        for (Map<String, Object> u : filas) {
            Long usuarioId = ((Number) u.get("id")).longValue();
            String dni = texto(u.get("dni"));
            if (dni != null && !dni.matches("\\d{8}")) dni = null;

            Long lectorId = null;
            if (dni != null) {
                List<Long> existentes = jdbc.queryForList(
                        "select l.id from lector l where l.dni = ? and not exists "
                                + "(select 1 from usuario x where x.lector_id = l.id)", Long.class, dni);
                if (!existentes.isEmpty()) lectorId = existentes.get(0);
            }
            if (lectorId == null) {
                lectorId = insertarLector(codigoPara(texto(u.get("codigo"))), dni,
                        recortar(texto(u.get("nombre")), "Sin nombre"),
                        recortar(texto(u.get("apellido")), "Sin apellido"),
                        texto(u.get("email")));
                creados++;
            }
            jdbc.update("update usuario set lector_id = ? where id = ?", lectorId, usuarioId);
        }
        return creados;
    }

    /** Pasa los préstamos o reservas de usuario_id a lector_id y elimina la columna antigua. */
    private void moverAlLector(String tabla) {
        if (!columnaExiste(tabla, "usuario_id")) return;
        Integer pendientes = tx.execute(estado -> {
            int movidas = jdbc.update("update " + tabla + " t join usuario u on u.id = t.usuario_id "
                    + "set t.lector_id = u.lector_id where t.lector_id is null");
            log.info("Migración: {} fila(s) de {} pasaron al lector", movidas, tabla);
            return jdbc.queryForObject("select count(*) from " + tabla + " where lector_id is null", Integer.class);
        });
        if (pendientes != null && pendientes > 0) {
            // No se borra nada: se conserva usuario_id para no perder a quién pertenecen.
            throw new IllegalStateException("Migración incompleta: " + pendientes + " fila(s) de " + tabla
                    + " no tienen lector. Revisa los datos antes de volver a arrancar (hay respaldo en respaldos/).");
        }
        for (String fk : clavesForaneas(tabla, "usuario_id")) {
            jdbc.execute("alter table " + tabla + " drop foreign key `" + fk + "`");
        }
        jdbc.execute("alter table " + tabla + " drop column usuario_id");
        jdbc.execute("alter table " + tabla + " modify lector_id bigint not null");
        log.info("Migración: {} ahora pertenece a lector (columna usuario_id eliminada)", tabla);
    }

    private Long insertarLector(String codigo, String dni, String nombres, String apellidos, String correo) {
        var clave = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(
                    "insert into lector (codigo, dni, nombres, apellidos, telefono, correo, estado) "
                            + "values (?, ?, ?, ?, null, ?, 'ACTIVO')", Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, codigo);
            ps.setString(2, dni);
            ps.setString(3, nombres);
            ps.setString(4, apellidos);
            ps.setString(5, correo != null && correo.length() <= 120 ? correo : null);
            return ps;
        }, clave);
        return clave.getKey().longValue();
    }

    /** Conserva el código si ya tiene el formato LEC-XXXXXXXX y está libre; si no, genera uno. */
    private String codigoPara(String anterior) {
        if (anterior != null && anterior.matches("LEC-[0-9A-F]{8}") && !codigoUsado(anterior)) return anterior;
        String codigo;
        do {
            codigo = "LEC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        } while (codigoUsado(codigo));
        if (anterior != null) log.info("Migración: el código {} pasa a {}", anterior, codigo);
        return codigo;
    }

    private boolean codigoUsado(String codigo) {
        Integer n = jdbc.queryForObject("select count(*) from lector where codigo = ?", Integer.class, codigo);
        return n != null && n > 0;
    }

    // ---- 2. Estado de los préstamos ----

    void migrarEtapasDePrestamo() {
        if (!columnaExiste("prestamo", "estado")) return;
        int completados = jdbc.update("update prestamo set estado = case when fecha_devolucion is null "
                + "then 'ACTIVO' else 'DEVUELTO' end where estado is null");
        if (completados > 0) log.info("Migración: estado asignado a {} préstamo(s) existentes", completados);
        // Las solicitudes POR_RECOGER aún no tienen fecha de préstamo ni de devolución.
        for (String columna : List.of("fecha_prestamo", "fecha_estimada")) {
            if (columnaObligatoria("prestamo", columna)) {
                jdbc.execute("alter table prestamo modify " + columna + " date null");
            }
        }
    }

    // ---- 3. Texto de autor → Autor ----

    void migrarAutores() {
        if (!columnaExiste("libro", "autor")) return;
        Integer enlazados = tx.execute(estado -> {
            List<Map<String, Object>> libros = jdbc.queryForList(
                    "select l.id, l.autor from libro l where not exists "
                            + "(select 1 from libro_autor la where la.libro_id = l.id) order by l.id");
            int total = 0;
            for (Map<String, Object> libro : libros) {
                Long libroId = ((Number) libro.get("id")).longValue();
                List<String> nombres = AutorServicio.separarNombres(texto(libro.get("autor")));
                if (nombres.isEmpty()) {
                    log.warn("Migración: el libro {} no tenía autor; se le asigna \"{}\"", libroId, AUTOR_DESCONOCIDO);
                    nombres = List.of(AUTOR_DESCONOCIDO);
                }
                Set<Long> autores = new LinkedHashSet<>();
                for (String nombre : nombres) autores.add(autorConNombre(nombre));
                for (Long autorId : autores) {
                    jdbc.update("insert into libro_autor (libro_id, autor_id) values (?, ?)", libroId, autorId);
                }
                total++;
            }
            return total;
        });
        Integer sinAutor = jdbc.queryForObject("select count(*) from libro l where not exists "
                + "(select 1 from libro_autor la where la.libro_id = l.id)", Integer.class);
        if (sinAutor != null && sinAutor > 0) {
            throw new IllegalStateException("Migración incompleta: " + sinAutor + " libro(s) sin autor.");
        }
        jdbc.execute("alter table libro drop column autor");
        log.info("Migración: {} libro(s) enlazados con sus autores; columna libro.autor eliminada", enlazados);
    }

    /**
     * Id del autor con ese nombre, creándolo si no existe. La comparación la hace MySQL con la
     * collation de la columna (sin distinguir mayúsculas), la misma que usa su índice único.
     */
    private Long autorConNombre(String nombre) {
        List<Long> ids = jdbc.queryForList("select id from autor where nombre = ?", Long.class, nombre);
        if (!ids.isEmpty()) return ids.get(0);
        var clave = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("insert into autor (nombre) values (?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, nombre);
            return ps;
        }, clave);
        return clave.getKey().longValue();
    }

    // ---- Consultas a information_schema ----

    /** "u.columna" si existe en la tabla; si no, "null as columna" para que la consulta no falle. */
    private String columnaOpcional(String tabla, String columna) {
        return columnaExiste(tabla, columna) ? "u." + columna : "null as " + columna;
    }

    boolean columnaExiste(String tabla, String columna) {
        Integer n = jdbc.queryForObject("select count(*) from information_schema.columns "
                + "where table_schema = database() and table_name = ? and column_name = ?",
                Integer.class, tabla, columna);
        return n != null && n > 0;
    }

    private boolean columnaObligatoria(String tabla, String columna) {
        List<String> r = jdbc.queryForList("select is_nullable from information_schema.columns "
                + "where table_schema = database() and table_name = ? and column_name = ?",
                String.class, tabla, columna);
        return !r.isEmpty() && "NO".equalsIgnoreCase(r.get(0));
    }

    private List<String> clavesForaneas(String tabla, String columna) {
        return new ArrayList<>(jdbc.queryForList("select constraint_name from information_schema.key_column_usage "
                + "where table_schema = database() and table_name = ? and column_name = ? "
                + "and referenced_table_name is not null", String.class, tabla, columna));
    }

    private static String texto(Object valor) {
        if (valor == null) return null;
        String limpio = valor.toString().trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }

    private static String recortar(String valor, String siFalta) {
        if (valor == null) return siFalta;
        return valor.length() > 80 ? valor.substring(0, 80).trim() : valor;
    }
}
