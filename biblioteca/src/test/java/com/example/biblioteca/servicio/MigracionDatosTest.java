package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Prueba de integración de la migración con MySQL/MariaDB real, en una base de pruebas propia
 * (biblioteca_test_migracion, se crea si no existe y se borra al terminar). Hibernate crea el esquema
 * nuevo; la prueba lo devuelve a la forma antigua (usuario con datos personales, prestamo.usuario_id,
 * libro.autor como texto), carga datos de ejemplo y ejecuta la migración.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:mysql://localhost:3306/biblioteca_test_migracion?createDatabaseIfNotExist=true",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class MigracionDatosTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MigracionDatos migracion;

    @BeforeEach
    void esquemaAntiguo() {
        jdbc.execute("set foreign_key_checks = 0");
        for (String t : List.of("libro_autor", "autor", "portada", "prestamo", "reserva", "usuario", "lector", "libro")) {
            jdbc.execute("delete from " + t);
        }
        jdbc.execute("set foreign_key_checks = 1");
        if (!migracion.columnaExiste("usuario", "nombre")) {
            jdbc.execute("alter table usuario add column nombre varchar(255) not null, add column apellido varchar(255) not null, "
                    + "add column codigo varchar(255) not null, add column dni varchar(8) null, "
                    + "add unique key uk_usuario_codigo (codigo), add unique key uk_usuario_dni (dni)");
            for (String t : List.of("prestamo", "reserva")) {
                jdbc.execute("alter table " + t + " add column usuario_id bigint not null, "
                        + "add constraint fk_" + t + "_usuario foreign key (usuario_id) references usuario (id)");
            }
            jdbc.execute("alter table prestamo modify fecha_prestamo date not null, modify fecha_estimada date not null");
            jdbc.execute("alter table libro add column autor varchar(255) not null default ''");
        }
        // La migración deja lector_id NOT NULL; en el esquema antiguo recién agregado aún puede faltar.
        jdbc.execute("alter table prestamo modify lector_id bigint null");
        jdbc.execute("alter table reserva modify lector_id bigint null");

        jdbc.update("insert into usuario (id, nombre, apellido, codigo, dni, email, clave, rol) values "
                + "(1, 'Admin', 'Biblioteca', 'ADMIN001', null, 'admin@test.local', 'x', 'ADMIN'), "
                + "(2, 'Lucía', 'Fernández', '2026001452', '87994553', 'lucia@test.local', 'x', 'LECTOR'), "
                + "(3, 'Renato', 'Chozo', 'LEC-C99B9A36', null, 'renato@test.local', 'x', 'LECTOR')");
        jdbc.update("insert into libro (id, titulo, autor, disponible, ejemplares_totales, ejemplares_disponibles) values "
                + "(1, 'Fundamentos de bases de datos', 'Abraham Silberschatz, Henry F. Korth y S. Sudarshan', true, 2, 2), "
                + "(2, 'Sistemas operativos', 'abraham silberschatz', true, 1, 1), "
                + "(3, 'La rebelión de las masas', 'José Ortega y Gasset', true, 1, 1), "
                + "(4, 'Sin autor', '  ', true, 1, 1)");
        jdbc.update("insert into prestamo (id, libro_id, usuario_id, fecha_prestamo, fecha_estimada, fecha_devolucion) values "
                + "(1, 1, 2, '2026-10-12', '2026-10-25', '2026-10-20'), "
                + "(2, 2, 3, '2026-11-16', '2026-11-30', null)");
        jdbc.update("insert into reserva (id, libro_id, usuario_id, fecha_reserva, estado) values "
                + "(1, 3, 2, '2026-11-01 10:00:00', 'PENDIENTE')");
    }

    @Test
    @DisplayName("Crea un lector por cada usuario LECTOR con sus datos y le pasa préstamos y reservas")
    void migraLectores() {
        migracion.run(null);

        assertEquals(2, jdbc.queryForObject("select count(*) from lector", Integer.class));
        Map<String, Object> lucia = jdbc.queryForMap("select * from lector where dni = '87994553'");
        assertEquals("Lucía", lucia.get("nombres"));
        assertEquals("Fernández", lucia.get("apellidos"));
        assertEquals("lucia@test.local", lucia.get("correo"));
        assertEquals("ACTIVO", lucia.get("estado"));
        // El código antiguo no tenía el formato LEC-XXXXXXXX: se genera uno nuevo.
        assertTrue(((String) lucia.get("codigo")).matches("LEC-[0-9A-F]{8}"));
        // Un lector sin DNI se migra igual (podrá registrarlo luego) y conserva su código válido.
        Map<String, Object> renato = jdbc.queryForMap("select * from lector where codigo = 'LEC-C99B9A36'");
        assertNull(renato.get("dni"));

        assertEquals(lucia.get("id"), jdbc.queryForObject("select lector_id from usuario where id = 2", Long.class));
        assertNull(jdbc.queryForObject("select lector_id from usuario where id = 1", Long.class), "el admin no tiene lector");
        assertEquals(lucia.get("id"), jdbc.queryForObject("select lector_id from prestamo where id = 1", Long.class));
        assertEquals(renato.get("id"), jdbc.queryForObject("select lector_id from prestamo where id = 2", Long.class));
        assertEquals(lucia.get("id"), jdbc.queryForObject("select lector_id from reserva where id = 1", Long.class));

        assertFalse(migracion.columnaExiste("prestamo", "usuario_id"));
        assertFalse(migracion.columnaExiste("reserva", "usuario_id"));
        for (String c : List.of("nombre", "apellido", "codigo", "dni")) {
            assertFalse(migracion.columnaExiste("usuario", c), "usuario." + c + " debería eliminarse");
        }
    }

    @Test
    @DisplayName("Los préstamos antiguos quedan ACTIVO o DEVUELTO y las fechas pasan a admitir null")
    void migraEstados() {
        migracion.run(null);
        assertEquals("DEVUELTO", jdbc.queryForObject("select estado from prestamo where id = 1", String.class));
        assertEquals("ACTIVO", jdbc.queryForObject("select estado from prestamo where id = 2", String.class));
        assertEquals("YES", jdbc.queryForObject("select is_nullable from information_schema.columns where "
                + "table_schema = database() and table_name = 'prestamo' and column_name = 'fecha_prestamo'", String.class));
    }

    @Test
    @DisplayName("Separa el texto de autor por comas, sin duplicar autores y sin romper 'Ortega y Gasset'")
    void migraAutores() {
        migracion.run(null);
        List<String> autores = jdbc.queryForList("select nombre from autor order by nombre", String.class);
        assertEquals(List.of("Abraham Silberschatz", "Autor desconocido", "Henry F. Korth", "José Ortega y Gasset",
                "S. Sudarshan"), autores);
        assertEquals(3, jdbc.queryForObject("select count(*) from libro_autor where libro_id = 1", Integer.class));
        // "abraham silberschatz" (libro 2) reutiliza el autor ya creado.
        assertEquals(jdbc.queryForObject("select id from autor where nombre = 'Abraham Silberschatz'", Long.class),
                jdbc.queryForObject("select autor_id from libro_autor where libro_id = 2", Long.class));
        assertEquals(0, jdbc.queryForObject("select count(*) from libro l where not exists "
                + "(select 1 from libro_autor la where la.libro_id = l.id)", Integer.class));
        assertFalse(migracion.columnaExiste("libro", "autor"));
    }

    @Test
    @DisplayName("Arranca aunque usuario tenga columnas antiguas recreadas (nombre) pero no dni")
    void columnasAntiguasIncompletas() {
        migracion.run(null);
        // Una versión vieja con ddl-auto=update vuelve a crear nombre/apellido/codigo vacíos, sin dni.
        jdbc.execute("alter table usuario add column nombre varchar(255) not null default '', "
                + "add column apellido varchar(255) not null default '', add column codigo varchar(255) not null default ''");
        int lectores = jdbc.queryForObject("select count(*) from lector", Integer.class);

        assertDoesNotThrow(() -> migracion.run(null));
        assertEquals(lectores, jdbc.queryForObject("select count(*) from lector", Integer.class));
        for (String c : List.of("nombre", "apellido", "codigo", "dni")) {
            assertFalse(migracion.columnaExiste("usuario", c), "usuario." + c + " debería eliminarse");
        }
    }

    @Test
    @DisplayName("Ejecutarla otra vez no cambia nada")
    void esIdempotente() {
        migracion.run(null);
        int lectores = jdbc.queryForObject("select count(*) from lector", Integer.class);
        int autores = jdbc.queryForObject("select count(*) from autor", Integer.class);
        assertDoesNotThrow(() -> migracion.run(null));
        assertEquals(lectores, jdbc.queryForObject("select count(*) from lector", Integer.class));
        assertEquals(autores, jdbc.queryForObject("select count(*) from autor", Integer.class));
    }
}
