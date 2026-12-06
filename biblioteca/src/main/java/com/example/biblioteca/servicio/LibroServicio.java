package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.ResumenCatalogo;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.util.List;
import java.util.Locale;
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

    private final LibroRepositorio libros;
    private final CategoriaRepositorio categorias;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservasRepo;
    private final ReservaServicio reservas;
    private final PortadaRepositorio portadas;

    public LibroServicio(LibroRepositorio libros, CategoriaRepositorio categorias,
                         PrestamoRepositorio prestamos, ReservaRepositorio reservasRepo,
                         ReservaServicio reservas, PortadaRepositorio portadas) {
        this.libros = libros;
        this.categorias = categorias;
        this.prestamos = prestamos;
        this.reservasRepo = reservasRepo;
        this.reservas = reservas;
        this.portadas = portadas;
    }

    public List<Libro> listar() { return libros.findAll(Sort.by("titulo")); }

    /** Catálogo paginado. categoriaId null = todas; estado: todos, disponibles o prestados. */
    public Pagina<Libro> buscar(String texto, Long categoriaId, String estado, int pagina, int tamano) {
        String filtro = estado == null ? "todos" : estado.trim().toLowerCase(Locale.ROOT);
        if (!ESTADOS.contains(filtro)) filtro = "todos";
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 100),
                Sort.by("titulo").and(Sort.by("id")));
        return Pagina.de(libros.buscar(q, categoriaId == null ? -1L : categoriaId, filtro, orden));
    }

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

    private void normalizarIsbn(Libro libro) {
        if (libro.getIsbn() != null && libro.getIsbn().isBlank()) libro.setIsbn(null);
        if (libro.getIsbn() != null) libro.setIsbn(libro.getIsbn().trim());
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
        verificarCategoria(dato);
        return libros.save(dato);
    }

    @Transactional
    public Libro actualizar(Long id, Libro dato) {
        Libro actual = obtener(id);
        verificarCategoria(dato);
        normalizarIsbn(dato);
        actual.setTitulo(dato.getTitulo());
        actual.setAutor(dato.getAutor());
        actual.setEditorial(dato.getEditorial());
        actual.setIsbn(dato.getIsbn());
        actual.setAnioPublicacion(dato.getAnioPublicacion());
        actual.setCategoria(dato.getCategoria());
        if (dato.getEjemplaresTotales() > 0) {
            // "Ocupados" incluye los prestados y los apartados para reservas.
            int ocupados = actual.getEjemplaresTotales() - actual.getEjemplaresDisponibles();
            if (dato.getEjemplaresTotales() < ocupados) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puede reducir el inventario a " + dato.getEjemplaresTotales()
                                + ": hay " + ocupados + " ejemplares prestados o apartados para reservas.");
            }
            actual.setEjemplaresTotales(dato.getEjemplaresTotales());
            actual.setEjemplaresDisponibles(dato.getEjemplaresTotales() - ocupados);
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
