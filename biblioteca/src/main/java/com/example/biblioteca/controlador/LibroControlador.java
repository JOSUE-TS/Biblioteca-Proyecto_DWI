package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.ResumenCatalogo;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Portada;
import com.example.biblioteca.servicio.LibroServicio;
import com.example.biblioteca.servicio.PortadaServicio;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/libros")
public class LibroControlador {
    private final LibroServicio servicio;
    private final PortadaServicio portadas;
    public LibroControlador(LibroServicio servicio, PortadaServicio portadas) {
        this.servicio = servicio;
        this.portadas = portadas;
    }

    @GetMapping
    public List<Libro> listar() { return servicio.listar(); }
    /** Catálogo paginado: q (título, autor, categoría o ISBN), categoriaId, estado, autorId y editorial. */
    @GetMapping("/pagina")
    public Pagina<Libro> pagina(@RequestParam(defaultValue = "") String q,
                                @RequestParam(required = false) Long categoriaId,
                                @RequestParam(defaultValue = "todos") String estado,
                                @RequestParam(required = false) Long autorId,
                                @RequestParam(defaultValue = "") String editorial,
                                @RequestParam(defaultValue = "0") int pagina,
                                @RequestParam(defaultValue = "12") int tamano) {
        return servicio.buscar(q, categoriaId, estado, autorId, editorial, pagina, tamano);
    }

    /** Editoriales registradas en los libros, con su cantidad de libros. */
    @GetMapping("/editoriales")
    public List<LibroServicio.Editorial> editoriales() { return servicio.editoriales(); }

    public record CambioEditorial(String actual, String nuevo) { }

    /** Renombra una editorial en todos sus libros (solo ADMIN, como todo cambio en /libros). */
    @PutMapping("/editoriales")
    public java.util.Map<String, Integer> renombrarEditorial(@RequestBody CambioEditorial cambio) {
        return java.util.Map.of("librosActualizados", servicio.renombrarEditorial(cambio.actual(), cambio.nuevo()));
    }

    /** Totales del catálogo completo para las tarjetas de resumen. */
    @GetMapping("/resumen")
    public ResumenCatalogo resumen() { return servicio.resumen(); }

    @GetMapping("/{id}")
    public Libro obtener(@PathVariable Long id) { return servicio.obtener(id); }
    @PostMapping
    public Libro crear(@Valid @RequestBody Libro dato) { return servicio.crear(dato); }
    @PutMapping("/{id}")
    public Libro actualizar(@PathVariable Long id, @Valid @RequestBody Libro dato) {
        return servicio.actualizar(id, dato);
    }

    /** Sube o reemplaza la portada (solo ADMIN). Devuelve el libro con la nueva portadaUrl. */
    @PostMapping(value = "/{id}/portada", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Libro subirPortada(@PathVariable Long id, @RequestPart("archivo") MultipartFile archivo) {
        return portadas.guardar(id, archivo);
    }

    /**
     * Imagen de la portada (pública, para usarla en <img>). Si la URL trae ?v=..., la respuesta
     * se puede guardar en caché un año: al reemplazar la portada cambia v y el navegador pide la nueva.
     */
    @GetMapping("/{id}/portada")
    public ResponseEntity<byte[]> verPortada(@PathVariable Long id,
                                             @RequestParam(name = "v", required = false) String version) {
        Portada portada = portadas.obtener(id);
        CacheControl cache = version != null
                ? CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable()
                : CacheControl.noCache();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(portada.getTipoContenido()))
                .contentLength(portada.getTamano())
                .cacheControl(cache)
                .body(portada.getDatos());
    }

    /** Quita la portada (solo ADMIN). */
    @DeleteMapping("/{id}/portada")
    public Libro quitarPortada(@PathVariable Long id) { return portadas.eliminar(id); }

    /** Elimina el libro y su portada. */
    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id) { servicio.eliminar(id); }
}
