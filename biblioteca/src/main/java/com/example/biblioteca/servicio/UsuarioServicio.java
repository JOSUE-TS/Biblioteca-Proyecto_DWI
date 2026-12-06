package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.Perfil;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UsuarioServicio {
    public static final int CLAVE_MINIMA = 8;

    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder claves;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservas;
    private final ValidadorLector validador;
    private final ReglasPrestamo reglas;

    public UsuarioServicio(UsuarioRepositorio usuarios, PasswordEncoder claves,
                           PrestamoRepositorio prestamos, ReservaRepositorio reservas,
                           ValidadorLector validador, ReglasPrestamo reglas) {
        this.usuarios = usuarios;
        this.claves = claves;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.validador = validador;
        this.reglas = reglas;
    }

    public List<Usuario> listar() { return usuarios.findAll(Sort.by("apellido", "nombre")); }

    public Pagina<Usuario> buscar(String texto, int pagina, int tamano) {
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Math.min(Math.max(tamano, 1), 100),
                Sort.by("apellido", "nombre", "id"));
        return Pagina.de(usuarios.buscar(q, orden));
    }

    public Usuario obtener(Long id) {
        return usuarios.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    public Usuario obtenerPorEmail(String email) {
        return usuarios.findByEmail(email).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    public Usuario crear(Usuario dato) {
        validarClave(dato.getClave());
        if (dato.getRol() == null) dato.setRol(Usuario.Rol.LECTOR);
        dato.setDni(validarDni(dato.getDni(), dato.getRol(), null));
        dato.setId(null);
        if (dato.getEmail() != null) dato.setEmail(dato.getEmail().trim());
        if (dato.getEmail() != null && usuarios.findByEmail(dato.getEmail()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese correo.");
        }
        // El código siempre lo asigna el sistema; se ignora cualquier valor enviado.
        dato.setCodigo(generarCodigo(dato.getRol()));
        dato.setClave(claves.encode(dato.getClave()));
        return usuarios.save(dato);
    }

    /** Código único con prefijo según el rol: LEC-XXXXXXXX para lectores y ADM-XXXXXXXX para administradores. */
    private String generarCodigo(Usuario.Rol rol) {
        String prefijo = rol == Usuario.Rol.ADMIN ? "ADM-" : "LEC-";
        String codigo;
        do {
            codigo = prefijo + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } while (usuarios.existsByCodigo(codigo));
        return codigo;
    }

    /**
     * Edición desde el panel de administración.
     * emailActual es el correo de quien hace el cambio, para impedir que se quite a sí mismo el rol
     * o cambie su propio correo (su sesión dejaría de ser válida).
     */
    public Usuario actualizar(Long id, Usuario dato, String emailActual) {
        Usuario actual = obtener(id);
        boolean esMiCuenta = actual.getEmail().equalsIgnoreCase(emailActual);
        String nuevoEmail = dato.getEmail() == null ? actual.getEmail() : dato.getEmail().trim();

        if (esMiCuenta && !nuevoEmail.equalsIgnoreCase(actual.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No puedes cambiar tu propio correo mientras tienes la sesión iniciada.");
        }
        if (usuarios.existsByEmailAndIdNot(nuevoEmail, id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe otro usuario con ese correo.");
        }
        if (dato.getRol() != null && actual.getRol() == Usuario.Rol.ADMIN && dato.getRol() != Usuario.Rol.ADMIN) {
            if (esMiCuenta) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puedes quitarte el rol de administrador a ti mismo.");
            }
            verificarQuedaOtroAdmin();
        }
        Usuario.Rol rolFinal = dato.getRol() != null ? dato.getRol() : actual.getRol();
        actual.setDni(validarDni(dato.getDni(), rolFinal, id));
        if (dato.getClave() != null && !dato.getClave().isBlank()) {
            validarClave(dato.getClave());
            actual.setClave(claves.encode(dato.getClave()));
        }

        actual.setNombre(dato.getNombre());
        actual.setApellido(dato.getApellido());
        // El código no se modifica: identifica al usuario desde su creación.
        actual.setEmail(nuevoEmail);
        if (dato.getRol() != null) actual.setRol(dato.getRol());
        return usuarios.save(actual);
    }

    @Transactional
    public void eliminar(Long id, String emailActual) {
        Usuario usuario = obtener(id);
        if (usuario.getEmail().equalsIgnoreCase(emailActual)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No puedes eliminar tu propia cuenta.");
        }
        if (usuario.getRol() == Usuario.Rol.ADMIN) {
            verificarQuedaOtroAdmin();
        }
        long historial = prestamos.countByUsuarioId(id);
        if (historial > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar a " + usuario.getNombre() + " " + usuario.getApellido() + ": tiene "
                            + historial + (historial == 1 ? " préstamo registrado" : " préstamos registrados")
                            + " en el historial.");
        }
        if (reservas.existsByUsuarioIdAndEstadoIn(id, Reserva.ACTIVAS)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar: el usuario tiene reservas activas. Cancélalas primero.");
        }
        reservas.deleteByUsuarioId(id);
        usuarios.delete(usuario);
    }

    // ---- Perfil del usuario que inició sesión ----

    public Perfil perfil(String email) {
        Usuario usuario = obtenerPorEmail(email);
        Long id = usuario.getId();
        long activos = prestamos.countByUsuarioIdAndFechaDevolucionIsNull(id);
        long vencidos = prestamos.countByUsuarioIdAndFechaDevolucionIsNullAndFechaEstimadaBefore(id, LocalDate.now());
        BigDecimal deuda = prestamos.deudaDeUsuario(id);
        long reservasActivas = reservas.countByUsuarioIdAndEstadoIn(id, Reserva.ACTIVAS);
        String motivo = validador.motivoBloqueo(id);
        if (motivo == null) motivo = validador.motivoLimite(id);
        return new Perfil(usuario, activos, vencidos, deuda == null ? BigDecimal.ZERO : deuda,
                reservasActivas, reglas.getMaxPrestamosActivos(), motivo == null, motivo);
    }

    /**
     * El usuario edita su nombre. El DNI solo puede registrarlo él mismo si aún no tiene uno
     * (cuentas antiguas); después solo el administrador puede corregirlo.
     */
    public Usuario actualizarPerfil(String email, String nombre, String apellido, String dni) {
        Usuario usuario = obtenerPorEmail(email);
        usuario.setNombre(nombre.trim());
        usuario.setApellido(apellido.trim());
        if (usuario.getDni() == null && dni != null && !dni.isBlank()) {
            usuario.setDni(validarDni(dni, usuario.getRol(), usuario.getId()));
        }
        return usuarios.save(usuario);
    }

    public void cambiarClave(String email, String claveActual, String claveNueva) {
        Usuario usuario = obtenerPorEmail(email);
        if (claveActual == null || !claves.matches(claveActual, usuario.getClave())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña actual no es correcta.");
        }
        validarClave(claveNueva);
        if (claves.matches(claveNueva, usuario.getClave())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La nueva contraseña debe ser distinta de la actual.");
        }
        usuario.setClave(claves.encode(claveNueva));
        usuarios.save(usuario);
    }

    // ---- Reglas internas ----

    static void validarClave(String clave) {
        if (clave == null || clave.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La contraseña es obligatoria.");
        }
        if (clave.length() < CLAVE_MINIMA) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "La contraseña debe tener al menos " + CLAVE_MINIMA + " caracteres.");
        }
    }

    /**
     * Normaliza y valida el DNI: 8 dígitos y sin repetir. Obligatorio para lectores;
     * opcional para administradores. idActual = null al crear.
     */
    private String validarDni(String dni, Usuario.Rol rol, Long idActual) {
        String limpio = dni == null ? "" : dni.trim();
        if (limpio.isEmpty()) {
            if (rol == Usuario.Rol.LECTOR) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI es obligatorio para los lectores.");
            }
            return null;
        }
        if (!limpio.matches("\\d{8}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos.");
        }
        boolean repetido = idActual == null ? usuarios.existsByDni(limpio) : usuarios.existsByDniAndIdNot(limpio, idActual);
        if (repetido) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una cuenta registrada con ese DNI.");
        }
        return limpio;
    }

    private void verificarQuedaOtroAdmin() {
        if (usuarios.countByRol(Usuario.Rol.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Debe quedar al menos un administrador en el sistema.");
        }
    }
}
