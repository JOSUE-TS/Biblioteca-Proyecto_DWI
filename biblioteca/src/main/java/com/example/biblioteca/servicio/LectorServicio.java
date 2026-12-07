package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Lectores (clientes) de la biblioteca: registro en mostrador, edición y suspensión. */
@Service
public class LectorServicio {
    private final LectorRepositorio lectores;
    private final UsuarioRepositorio usuarios;

    public LectorServicio(LectorRepositorio lectores, UsuarioRepositorio usuarios) {
        this.lectores = lectores;
        this.usuarios = usuarios;
    }

    /** Listado paginado; estado: TODOS, ACTIVO o SUSPENDIDO. */
    @Transactional(readOnly = true)
    public Pagina<Lector> buscar(String texto, String estado, int pagina, int tamano) {
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        Lector.Estado filtro = null;
        if (estado != null && !estado.isBlank() && !"TODOS".equalsIgnoreCase(estado.trim())) {
            try {
                filtro = Lector.Estado.valueOf(estado.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignorado) {
                filtro = null;
            }
        }
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano),
                Sort.by("apellidos", "nombres", "id"));
        Pagina<Lector> resultado = Pagina.de(lectores.buscar(q, filtro, orden));
        conCuenta(resultado.contenido());
        return resultado;
    }

    @Transactional(readOnly = true)
    public Lector obtener(Long id) {
        Lector lector = lectores.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Lector no encontrado"));
        conCuenta(List.of(lector));
        return lector;
    }

    /** Busca por DNI exacto (mostrador). 400 si el DNI no tiene 8 dígitos, 404 si no existe. */
    @Transactional(readOnly = true)
    public Lector porDni(String dni) {
        String limpio = dni == null ? "" : dni.trim();
        if (!limpio.matches("\\d{8}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos.");
        }
        Lector lector = lectores.findByDni(limpio).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "No hay ningún lector registrado con el DNI " + limpio + "."));
        conCuenta(List.of(lector));
        return lector;
    }

    /** Registro en mostrador: el lector queda ACTIVO y sin cuenta web. */
    @Transactional
    public Lector crear(Lector dato) {
        Lector nuevo = new Lector();
        copiarDatos(dato, nuevo);
        nuevo.setDni(validarDni(dato.getDni(), null));
        nuevo.setEstado(Lector.Estado.ACTIVO);
        nuevo.setCodigo(generarCodigo());
        return lectores.save(nuevo);
    }

    /** Edita los datos personales. El código no cambia; el estado se cambia con suspender/activar. */
    @Transactional
    public Lector actualizar(Long id, Lector dato) {
        Lector actual = obtener(id);
        copiarDatos(dato, actual);
        actual.setDni(validarDni(dato.getDni(), id));
        return lectores.save(actual);
    }

    @Transactional
    public Lector cambiarEstado(Long id, Lector.Estado estado) {
        Lector lector = obtener(id);
        if (lector.getEstado() == estado) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, estado == Lector.Estado.SUSPENDIDO
                    ? "El lector ya está suspendido." : "El lector ya está activo.");
        }
        lector.setEstado(estado);
        return lectores.save(lector);
    }

    /** Código único LEC-XXXXXXXX. */
    public String generarCodigo() {
        String codigo;
        do {
            codigo = "LEC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        } while (lectores.existsByCodigo(codigo));
        return codigo;
    }

    /**
     * DNI de 8 dígitos y único entre los lectores. idActual = null al crear.
     * Se usa también en el registro web y en el perfil.
     */
    public String validarDni(String dni, Long idActual) {
        String limpio = dni == null ? "" : dni.trim();
        if (limpio.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI es obligatorio.");
        }
        if (!limpio.matches("\\d{8}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos.");
        }
        boolean repetido = idActual == null ? lectores.existsByDni(limpio) : lectores.existsByDniAndIdNot(limpio, idActual);
        if (repetido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe un lector registrado con ese DNI.");
        }
        return limpio;
    }

    /** Nombres, apellidos, teléfono y correo, sin espacios sobrantes (vacío = null). */
    static void copiarDatos(Lector origen, Lector destino) {
        String nombres = texto(origen.getNombres());
        String apellidos = texto(origen.getApellidos());
        if (nombres == null || apellidos == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Los nombres y apellidos son obligatorios.");
        }
        String telefono = texto(origen.getTelefono());
        if (telefono != null && !telefono.matches("[0-9 +()-]{6,20}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "El teléfono solo puede tener números, espacios y los signos + ( ) - (6 a 20 caracteres).");
        }
        destino.setNombres(nombres);
        destino.setApellidos(apellidos);
        destino.setTelefono(telefono);
        destino.setCorreo(texto(origen.getCorreo()));
    }

    /** Completa el campo "cuenta" (correo de la cuenta web) de los lectores indicados con una sola consulta. */
    private void conCuenta(List<Lector> lista) {
        if (lista.isEmpty()) return;
        Map<Long, String> cuentas = usuarios.findByLectorIdIn(lista.stream().map(Lector::getId).toList()).stream()
                .collect(Collectors.toMap(u -> u.getLector().getId(), Usuario::getEmail, (a, b) -> a));
        lista.forEach(l -> l.setCuenta(cuentas.get(l.getId())));
    }

    private static String texto(String valor) {
        if (valor == null) return null;
        String limpio = valor.trim().replaceAll("\\s+", " ");
        return limpio.isEmpty() ? null : limpio;
    }
}
