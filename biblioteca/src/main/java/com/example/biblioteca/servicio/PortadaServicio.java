package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Portada;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Portadas de los libros guardadas en MySQL (tabla "portada").
 * Libro.portadaUrl guarda la URL pública con un parámetro de versión (?v=...) que cambia
 * cada vez que se sube una portada nueva, para que el navegador no muestre la anterior.
 */
@Service
public class PortadaServicio {
    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private final PortadaRepositorio portadas;
    private final LibroRepositorio libros;

    public PortadaServicio(PortadaRepositorio portadas, LibroRepositorio libros) {
        this.portadas = portadas;
        this.libros = libros;
    }

    /** Guarda la portada del libro o reemplaza la que tenía. Devuelve el libro con su nueva URL. */
    @Transactional
    public Libro guardar(Long libroId, MultipartFile archivo) {
        Libro libro = libro(libroId);
        if (archivo == null || archivo.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona una imagen de portada.");
        }
        if (archivo.getSize() > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen no debe superar 5 MB.");
        }
        byte[] datos;
        try {
            datos = archivo.getBytes();
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo leer la imagen enviada.", ex);
        }
        return guardarDatos(libro, datos);
    }

    /** Usado por la migración desde la carpeta uploads/portadas. */
    @Transactional
    public Libro guardarDatos(Long libroId, byte[] datos) {
        return guardarDatos(libro(libroId), datos);
    }

    /** Portada del libro con sus bytes, o 404 si no tiene. */
    @Transactional(readOnly = true)
    public Portada obtener(Long libroId) {
        return portadas.findByLibroId(libroId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "El libro no tiene portada."));
    }

    /** Quita la portada del libro (si no tenía, no hace nada). */
    @Transactional
    public Libro eliminar(Long libroId) {
        Libro libro = libro(libroId);
        portadas.eliminarPorLibro(libroId);
        libro.setPortadaUrl(null);
        return libros.save(libro);
    }

    /** image/png, image/jpeg o image/webp según los primeros bytes; si no coincide, 400. */
    static String tipoDe(byte[] b) {
        if (b.length >= 8 && (b[0] & 0xff) == 0x89 && b[1] == 0x50 && b[2] == 0x4e && b[3] == 0x47
                && b[4] == 0x0d && b[5] == 0x0a && b[6] == 0x1a && b[7] == 0x0a) return "image/png";
        if (b.length >= 3 && (b[0] & 0xff) == 0xff && (b[1] & 0xff) == 0xd8 && (b[2] & 0xff) == 0xff)
            return "image/jpeg";
        if (b.length >= 12 && new String(b, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(b, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) return "image/webp";
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Usa una imagen JPG, PNG o WEBP válida.");
    }

    static String url(Long libroId, LocalDateTime fecha) {
        long version = fecha.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        return "/libros/" + libroId + "/portada?v=" + version;
    }

    private Libro guardarDatos(Libro libro, byte[] datos) {
        if (datos.length > MAX_BYTES) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La imagen no debe superar 5 MB.");
        }
        String tipo = tipoDe(datos);
        Portada portada = portadas.findByLibroId(libro.getId()).orElseGet(() -> {
            Portada nueva = new Portada();
            nueva.setLibro(libro);
            return nueva;
        });
        LocalDateTime ahora = LocalDateTime.now();
        portada.setDatos(datos);
        portada.setTipoContenido(tipo);
        portada.setTamano(datos.length);
        portada.setFechaSubida(ahora);
        portadas.save(portada);
        libro.setPortadaUrl(url(libro.getId(), ahora));
        return libros.save(libro);
    }

    private Libro libro(Long id) {
        return libros.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));
    }
}
