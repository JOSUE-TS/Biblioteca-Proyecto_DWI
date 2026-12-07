package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AutorServicio {
    /** Último separador de una lista "A, B y C" (también "A, B & C"). */
    private static final Pattern ULTIMO_SEPARADOR = Pattern.compile("\\s+(?:y|&)\\s+");

    private final AutorRepositorio autores;
    private final LibroRepositorio libros;

    public AutorServicio(AutorRepositorio autores, LibroRepositorio libros) {
        this.autores = autores;
        this.libros = libros;
    }

    /** Autores ordenados por nombre, con la cantidad de libros de cada uno. */
    @Transactional(readOnly = true)
    public List<Autor> listar(String texto) {
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        List<Autor> lista = autores.buscar(q);
        conCantidades(lista, autores.librosPorAutor());
        return lista;
    }

    /** Listado paginado por nombre, con la cantidad de libros de los autores de la página. */
    @Transactional(readOnly = true)
    public Pagina<Autor> buscar(String texto, int pagina, int tamano) {
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano), Sort.by("nombre", "id"));
        Pagina<Autor> resultado = Pagina.de(autores.buscarPagina(Pagina.patron(texto), orden));
        List<Long> ids = resultado.contenido().stream().map(Autor::getId).toList();
        conCantidades(resultado.contenido(), ids.isEmpty() ? List.of() : autores.librosPorAutor(ids));
        return resultado;
    }

    private static void conCantidades(List<Autor> lista, List<Object[]> filas) {
        Map<Long, Long> cantidades = new LinkedHashMap<>();
        for (Object[] fila : filas) {
            cantidades.put(((Number) fila[0]).longValue(), ((Number) fila[1]).longValue());
        }
        lista.forEach(a -> a.setCantidadLibros(cantidades.getOrDefault(a.getId(), 0L)));
    }

    public Autor obtener(Long id) {
        return autores.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Autor no encontrado"));
    }

    @Transactional
    public Autor crear(Autor dato) {
        String nombre = normalizar(dato.getNombre());
        if (autores.findByNombreIgnoreCase(nombre).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe el autor “" + nombre + "”.");
        }
        return autores.save(new Autor(null, nombre));
    }

    @Transactional
    public Autor actualizar(Long id, Autor dato) {
        Autor actual = obtener(id);
        String nombre = normalizar(dato.getNombre());
        if (autores.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe el autor “" + nombre + "”.");
        }
        actual.setNombre(nombre);
        return autores.save(actual);
    }

    @Transactional
    public void eliminar(Long id) {
        Autor autor = obtener(id);
        long cantidad = libros.countByAutoresId(id);
        if (cantidad > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar a “" + autor.getNombre() + "”: figura en " + cantidad
                            + (cantidad == 1 ? " libro." : " libros.") + " Quítalo de esos libros primero.");
        }
        autores.delete(autor);
    }

    /** Nombre sin espacios repetidos; obligatorio y de hasta 150 caracteres. */
    static String normalizar(String nombre) {
        String limpio = nombre == null ? "" : nombre.trim().replaceAll("\\s+", " ");
        if (limpio.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del autor es obligatorio.");
        }
        if (limpio.length() > 150) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El nombre del autor admite hasta 150 caracteres.");
        }
        return limpio;
    }

    /**
     * Separa el texto antiguo del campo "autor" en nombres individuales.
     * Se corta por comas (y punto y coma); si hubo comas, el último tramo también se corta en
     * " y " / " & " ("A, B y C" → A, B, C). Sin comas no se corta en " y " para no romper
     * apellidos compuestos como "José Ortega y Gasset". Quita vacíos y repetidos (sin distinguir
     * mayúsculas) y conserva el orden.
     */
    public static List<String> separarNombres(String texto) {
        if (texto == null || texto.isBlank()) return List.of();
        String[] tramos = texto.split("[,;]");
        List<String> nombres = new ArrayList<>();
        for (int i = 0; i < tramos.length; i++) {
            boolean ultimoDeLista = tramos.length > 1 && i == tramos.length - 1;
            if (ultimoDeLista) {
                nombres.addAll(List.of(ULTIMO_SEPARADOR.split(tramos[i].trim())));
            } else {
                nombres.add(tramos[i]);
            }
        }
        Map<String, String> unicos = new LinkedHashMap<>();
        for (String n : nombres) {
            String limpio = n.trim().replaceAll("\\s+", " ");
            // "y Otros" / "et al." no son autores.
            if (limpio.isEmpty() || limpio.equalsIgnoreCase("otros") || limpio.equalsIgnoreCase("et al.")) continue;
            if (limpio.length() > 150) limpio = limpio.substring(0, 150).trim();
            unicos.putIfAbsent(limpio.toLowerCase(Locale.ROOT), limpio);
        }
        return List.copyOf(unicos.values());
    }
}
