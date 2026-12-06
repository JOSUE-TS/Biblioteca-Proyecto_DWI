package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.repositorio.LibroRepositorio;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

/**
 * Migración única: al arrancar, pasa a la tabla "portada" las imágenes que antes se guardaban
 * como archivos en biblioteca.portadas.directorio (uploads/portadas). Es el único uso que queda
 * de esa carpeta: AlmacenPortadas y ConfiguracionRecursosPortadas se eliminaron.
 *
 * Solo procesa libros cuya portadaUrl todavía empieza con /uploads/portadas/. Al migrar, la URL
 * cambia a /libros/{id}/portada?v=..., así que en el siguiente arranque ya no hay nada que hacer.
 * Los archivos originales no se borran: cuando confirmes que todo se ve bien, puedes eliminar la carpeta.
 */
@Component
public class MigracionPortadas implements ApplicationRunner {
    static final String PREFIJO_ANTIGUO = "/uploads/portadas/";
    private static final Logger log = LoggerFactory.getLogger(MigracionPortadas.class);

    private final LibroRepositorio libros;
    private final PortadaServicio portadas;
    /**
     * La carpeta configurada es relativa a la carpeta desde donde se arrancó el backend; por eso
     * hay copias en uploads/ de la raíz del proyecto (IntelliJ) y en biblioteca/uploads/ (mvnw).
     * Se buscan las dos.
     */
    private final List<Path> directorios;

    private final JdbcTemplate jdbc;

    public MigracionPortadas(LibroRepositorio libros, PortadaServicio portadas, JdbcTemplate jdbc,
                             @Value("${biblioteca.portadas.directorio:uploads/portadas}") String directorio) {
        this.libros = libros;
        this.portadas = portadas;
        this.jdbc = jdbc;
        Path actual = Path.of("").toAbsolutePath();
        this.directorios = Stream.of(actual, actual.resolve("biblioteca"), actual.getParent())
                .filter(Objects::nonNull)
                .map(base -> base.resolve(directorio).normalize())
                .distinct()
                .toList();
    }

    @Override
    public void run(ApplicationArguments args) {
        revisarLimiteMysql();
        var pendientes = libros.findByPortadaUrlStartingWith(PREFIJO_ANTIGUO);
        if (pendientes.isEmpty()) return;
        log.info("Migrando {} portada(s) desde {} a la base de datos", pendientes.size(), directorios);
        int migradas = 0;
        for (Libro libro : pendientes) {
            if (migrar(libro)) migradas++;
        }
        log.info("Portadas migradas: {} de {}", migradas, pendientes.size());
    }

    /**
     * MySQL rechaza cualquier consulta más grande que max_allowed_packet (en XAMPP viene en 1 MB),
     * así que una portada de 5 MB no se podría guardar. Solo se avisa: el valor lo cambia quien
     * administra MySQL (my.ini, sección [mysqld]).
     */
    private void revisarLimiteMysql() {
        if (jdbc == null) return;
        try {
            Long limite = jdbc.queryForObject("select @@max_allowed_packet", Long.class);
            if (limite != null && limite < PortadaServicio.MAX_BYTES + 1024 * 1024) {
                log.warn("MySQL tiene max_allowed_packet = {} KB: las portadas más grandes que eso no se "
                        + "podrán guardar. Pon max_allowed_packet=16M en la sección [mysqld] de my.ini "
                        + "y reinicia MySQL.", limite / 1024);
            }
        } catch (RuntimeException ex) {
            log.debug("No se pudo consultar max_allowed_packet", ex);
        }
    }

    boolean migrar(Libro libro) {
        String nombre = libro.getPortadaUrl().substring(PREFIJO_ANTIGUO.length());
        Optional<Path> encontrado = directorios.stream()
                .map(dir -> dir.resolve(nombre).normalize())
                .filter(ruta -> directorios.stream().anyMatch(ruta::startsWith)) // evita "../"
                .filter(Files::isRegularFile)
                .findFirst();
        if (encontrado.isEmpty()) {
            // Se deja la URL como está para reintentar en el próximo arranque.
            log.warn("Libro {}: no se encontró el archivo de portada {} en {}", libro.getId(), nombre, directorios);
            return false;
        }
        Path archivo = encontrado.get();
        try {
            portadas.guardarDatos(libro.getId(), Files.readAllBytes(archivo));
            return true;
        } catch (ResponseStatusException ex) {
            // Imagen dañada, de otro tipo o mayor a 5 MB: nunca se podrá migrar, se quita la referencia.
            log.warn("Libro {}: la portada {} no es válida ({}); se quita la referencia",
                    libro.getId(), archivo, ex.getReason());
            libro.setPortadaUrl(null);
            libros.save(libro);
            return false;
        } catch (IOException | RuntimeException ex) {
            log.warn("Libro {}: no se pudo migrar la portada {}", libro.getId(), archivo, ex);
            return false;
        }
    }
}
