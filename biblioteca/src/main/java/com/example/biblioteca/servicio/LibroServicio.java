package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.ResumenCatalogo;
import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.time.Year;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class LibroServicio {
    private static final Set<String> ESTADOS = Set.of("todos", "disponibles", "prestados");
    /** Primer año aceptado (imprenta de Gutenberg). */
    public static final int ANIO_MINIMO = 1450;

    private final LibroRepositorio libros;
    private final CategoriaRepositorio categorias;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservasRepo;
    private final ReservaServicio reservas;
    private final PortadaRepositorio portadas;
    private final AutorRepositorio autores;

    public LibroServicio(LibroRepositorio libros, CategoriaRepositorio categorias,
                         PrestamoRepositorio prestamos, ReservaRepositorio reservasRepo,
                         ReservaServicio reservas, PortadaRepositorio portadas, AutorRepositorio autores) {
        this.libros = libros;
        this.categorias = categorias;
        this.prestamos = prestamos;
        this.reservasRepo = reservasRepo;
        this.reservas = reservas;
        this.portadas = portadas;
        this.autores = autores;
    }

    public List<Libro> listar() { return libros.findAll(Sort.by("titulo")); }

    /** Catálogo paginado. categoriaId null = todas; estado: todos, disponibles o prestados. */
    public Pagina<Libro> buscar(String texto, Long categoriaId, String estado, int pagina, int tamano) {
        return buscar(texto, categoriaId, estado, null, null, pagina, tamano);
    }

    /** Catálogo paginado con filtros opcionales de autor (id) y editorial (nombre, sin distinguir mayúsculas). */
    public Pagina<Libro> buscar(String texto, Long categoriaId, String estado, Long autorId, String editorial,
                                int pagina, int tamano) {
        String filtro = estado == null ? "todos" : estado.trim().toLowerCase(Locale.ROOT);
        if (!ESTADOS.contains(filtro)) filtro = "todos";
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano),
                Sort.by("titulo").and(Sort.by("id")));
        String ed = editorial == null ? "" : editorial.trim().toLowerCase(Locale.ROOT);
        return Pagina.de(libros.buscar(q, categoriaId == null ? -1L : categoriaId, filtro,
                autorId == null ? -1L : autorId, ed, orden));
    }

    /** Editoriales con su cantidad de libros, en orden alfabético. */
    public List<Editorial> editoriales() {
        return libros.editoriales().stream()
                .map(f -> new Editorial((String) f[0], ((Number) f[1]).longValue()))
                .toList();
    }

    /** Renombra una editorial en todos sus libros; devuelve cuántos libros cambiaron. */
    @Transactional
    public int renombrarEditorial(String actual, String nuevo) {
        String origen = actual == null ? "" : actual.trim();
        String destino = nuevo == null ? "" : nuevo.trim();
        if (origen.isEmpty() || destino.isEmpty())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Indica la editorial actual y el nuevo nombre.");
        if (destino.length() > 255)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre de la editorial es demasiado largo.");
        int cambiados = libros.renombrarEditorial(origen.toLowerCase(Locale.ROOT), destino);
        if (cambiados == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Editorial no encontrada");
        return cambiados;
    }

    public record Editorial(String nombre, long libros) { }

    public ResumenCatalogo resumen() {
        List<Object[]> filas = libros.totales();
        if (filas.isEmpty()) return new ResumenCatalogo(0, 0, 0, 0);
        Object[] f = filas.get(0);
        long titulos = numero(f[0]);
        long ejemplares = numero(f[1]);
        long disponibles = numero(f[2]);
        return new ResumenCatalogo(titulos, ejemplares, disponibles, Math.max(0, ejemplares - disponibles));
    }

    public Libro obtener(Long id) {
        return libros.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Libro no encontrado"));
    }

    private void verificarCategoria(Libro libro) {
        if (libro.getCategoria() != null) {
            Long id = libro.getCategoria().getId();
            if (id == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Falta el ID de la categoría");
            libro.setCategoria(categorias.findById(id).orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Categoría no encontrada")));
        }
    }

    /**
     * Reemplaza los autores enviados (basta el id) por los guardados en la base.
     * Un libro debe tener al menos un autor.
     */
    private Set<Autor> resolverAutores(Libro libro) {
        List<Long> ids = libro.getAutores() == null ? List.of() : libro.getAutores().stream()
                .filter(Objects::nonNull).map(Autor::getId).filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selecciona al menos un autor.");
        }
        Set<Autor> encontrados = new LinkedHashSet<>(autores.findAllById(ids));
        if (encontrados.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Uno de los autores seleccionados no existe.");
        }
        return encontrados;
    }

    private void normalizarIsbn(Libro libro) {
        if (libro.getIsbn() != null && libro.getIsbn().isBlank()) libro.setIsbn(null);
        if (libro.getIsbn() != null) libro.setIsbn(libro.getIsbn().trim());
    }

    /**
     * ISBN-10 (9 dígitos + dígito o X) o ISBN-13 (13 dígitos). Se aceptan guiones y espacios
     * como separadores. Un ISBN vacío o null es válido (el campo es opcional).
     */
    public static boolean isbnValido(String isbn) {
        if (isbn == null || isbn.isBlank()) return true;
        String limpio = isbn.trim();
        if (!limpio.matches("[0-9Xx -]+")) return false;
        String digitos = limpio.replaceAll("[- ]", "");
        return digitos.matches("\\d{9}[\\dXx]") || digitos.matches("\\d{13}");
    }

    /** Valida ISBN y año de publicación (entre 1450 y el año actual). */
    private void validarDatos(Libro libro) {
        if (!isbnValido(libro.getIsbn())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El ISBN debe tener formato ISBN-10 o ISBN-13 (se aceptan guiones).");
        }
        Integer anio = libro.getAnioPublicacion();
        int actual = Year.now().getValue();
        if (anio != null && (anio < ANIO_MINIMO || anio > actual)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El año de publicación debe estar entre " + ANIO_MINIMO + " y " + actual + ".");
        }
    }

    public Libro crear(Libro dato) {
        dato.setId(null);
        int cantidad = dato.getEjemplaresTotales();
        if (cantidad < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Debe registrar al menos un ejemplar");
        dato.setEjemplaresTotales(cantidad);
        dato.setEjemplaresDisponibles(cantidad);
        dato.setDisponible(true);
        dato.setPortadaUrl(null); // la portada se sube después con POST /libros/{id}/portada
        normalizarIsbn(dato);
        validarDatos(dato);
        verificarCategoria(dato);
        dato.setAutores(resolverAutores(dato));
        return libros.save(dato);
    }

    @Transactional
    public Libro actualizar(Long id, Libro dato) {
        Libro actual = obtener(id);
        verificarCategoria(dato);
        normalizarIsbn(dato);
        validarDatos(dato);
        Set<Autor> autoresLibro = resolverAutores(dato);
        actual.setTitulo(dato.getTitulo());
        actual.setAutores(autoresLibro);
        actual.setEditorial(dato.getEditorial());
        actual.setIsbn(dato.getIsbn());
        actual.setAnioPublicacion(dato.getAnioPublicacion());
        actual.setCategoria(dato.getCategoria());
        if (dato.getEjemplaresTotales() > 0) {
            // "Ocupados" = préstamos entregados o por recoger + ejemplares apartados para reservas (DISPONIBLE).
            // Se cuentan en la base y se compara con los contadores del libro por si estuvieran desfasados.
            long prestados = prestamos.countByLibroIdAndEtapaIn(id, Prestamo.VIGENTES);
            long apartados = reservasRepo.countByLibroIdAndEstadoIn(id, Set.of(Reserva.Estado.DISPONIBLE));
            int segunContadores = Math.max(0, actual.getEjemplaresTotales() - actual.getEjemplaresDisponibles());
            int ocupados = (int) Math.max(prestados + apartados, segunContadores);
            if (dato.getEjemplaresTotales() < ocupados) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puede reducir el inventario a " + dato.getEjemplaresTotales()
                                + ": hay " + ocupados + " ejemplares prestados, por recoger o apartados para reservas.");
            }
            actual.setEjemplaresTotales(dato.getEjemplaresTotales());
            // Disponibles siempre dentro de [0, totales].
            int disponibles = Math.min(Math.max(dato.getEjemplaresTotales() - ocupados, 0), dato.getEjemplaresTotales());
            actual.setEjemplaresDisponibles(disponibles);
            actual.setDisponible(actual.getEjemplaresDisponibles() > 0);
            // Los ejemplares nuevos atienden primero a la lista de espera.
            reservas.apartarEjemplaresLibres(actual);
        }
        return libros.save(actual);
    }

    @Transactional
    public void eliminar(Long id) {
        Libro libro = obtener(id);
        long historial = prestamos.countByLibroId(id);
        if (historial > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar “" + libro.getTitulo() + "”: tiene " + historial
                            + (historial == 1 ? " préstamo registrado" : " préstamos registrados")
                            + " en el historial.");
        }
        long enEspera = reservasRepo.countByLibroIdAndEstadoIn(id, Reserva.ACTIVAS);
        if (enEspera > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar “" + libro.getTitulo() + "”: hay " + enEspera
                            + (enEspera == 1 ? " reserva activa." : " reservas activas.")
                            + " Cancélalas primero.");
        }
        reservasRepo.deleteByLibroId(id);
        portadas.eliminarPorLibro(id); // antes que el libro, por la clave foránea portada.libro_id
        libros.delete(libro);
    }

    private static long numero(Object valor) {
        return valor instanceof Number n ? n.longValue() : 0L;
    }
}
