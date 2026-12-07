package com.example.biblioteca.servicio;

import com.example.biblioteca.dto.DatosCuenta;
import com.example.biblioteca.dto.DatosRegistro;
import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.Perfil;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Cuentas de acceso (correo, contraseña y rol). Los datos personales están en {@link Lector};
 * eliminar una cuenta no borra al lector ni su historial.
 */
@Service
public class UsuarioServicio {
    public static final int CLAVE_MINIMA = 8;

    private final UsuarioRepositorio usuarios;
    private final LectorRepositorio lectores;
    private final LectorServicio lectorServicio;
    private final PasswordEncoder claves;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservas;
    private final ValidadorLector validador;
    private final ReglasPrestamo reglas;

    public UsuarioServicio(UsuarioRepositorio usuarios, LectorRepositorio lectores, LectorServicio lectorServicio,
                           PasswordEncoder claves, PrestamoRepositorio prestamos, ReservaRepositorio reservas,
                           ValidadorLector validador, ReglasPrestamo reglas) {
        this.usuarios = usuarios;
        this.lectores = lectores;
        this.lectorServicio = lectorServicio;
        this.claves = claves;
        this.prestamos = prestamos;
        this.reservas = reservas;
        this.validador = validador;
        this.reglas = reglas;
    }

    public List<Usuario> listar() { return usuarios.findAll(Sort.by("email")); }

    public Pagina<Usuario> buscar(String texto, int pagina, int tamano) {
        String q = texto == null || texto.isBlank() ? "" : "%" + texto.trim().toLowerCase(Locale.ROOT) + "%";
        var orden = PageRequest.of(Math.max(pagina, 0), Pagina.tamanoValido(tamano), Sort.by("email", "id"));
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

    /**
     * Lector enlazado a la cuenta que inició sesión. Lo usan los endpoints del lector
     * (solicitar, reservar, mis préstamos); una cuenta sin lector no puede usarlos.
     */
    public Long lectorIdDe(String email) {
        Lector lector = obtenerPorEmail(email).getLector();
        if (lector == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tu cuenta no está enlazada a un lector de la biblioteca.");
        }
        return lector.getId();
    }

    // ---- Registro web ----

    /**
     * Crea la cuenta de un lector. Si ya existe un lector con ese DNI y sin cuenta (registrado en
     * mostrador) se enlaza a él y se conservan sus datos; si no existe, se crea el lector.
     */
    @Transactional
    public Usuario registrar(DatosRegistro datos) {
        validarClave(datos.clave());
        String email = correoLibre(datos.email(), null);
        String dni = datos.dni() == null ? "" : datos.dni().trim();
        if (!dni.matches("\\d{8}")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El DNI debe tener 8 dígitos.");
        }

        Lector lector = lectores.findByDni(dni).orElse(null);
        if (lector != null) {
            if (usuarios.existsByLectorId(lector.getId())) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ya existe una cuenta para ese DNI. Si olvidaste tu contraseña, acércate al mostrador.");
            }
            // Protección mínima: si en mostrador se registró un correo, debe ser el mismo.
            if (lector.getCorreo() != null && !lector.getCorreo().equalsIgnoreCase(email)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Ese DNI ya está registrado en la biblioteca con otro correo. Usa ese correo o acércate al mostrador.");
            }
            if (lector.getCorreo() == null) lector.setCorreo(email);
            if (lector.getTelefono() == null && datos.telefono() != null && !datos.telefono().isBlank()) {
                lector.setTelefono(datos.telefono().trim());
            }
            lector = lectores.save(lector);
        } else {
            Lector nuevo = new Lector();
            nuevo.setNombres(datos.nombres());
            nuevo.setApellidos(datos.apellidos());
            nuevo.setTelefono(datos.telefono());
            nuevo.setCorreo(email);
            lector = lectorServicio.crear(conDni(nuevo, dni));
        }

        Usuario cuenta = new Usuario();
        cuenta.setEmail(email);
        cuenta.setClave(claves.encode(datos.clave()));
        cuenta.setRol(Usuario.Rol.LECTOR);
        cuenta.setLector(lector);
        return usuarios.save(cuenta);
    }

    // ---- Administración de cuentas ----

    @Transactional
    public Usuario crear(DatosCuenta datos) {
        validarClave(datos.clave());
        Usuario cuenta = new Usuario();
        cuenta.setEmail(correoLibre(datos.email(), null));
        cuenta.setRol(datos.rol());
        cuenta.setLector(lectorParaCuenta(datos.rol(), datos.dniLector(), null, null));
        cuenta.setClave(claves.encode(datos.clave()));
        return usuarios.save(cuenta);
    }

    /**
     * Edición desde el panel de administración.
     * emailActual es el correo de quien hace el cambio, para impedir que se quite a sí mismo el rol
     * o cambie su propio correo (su sesión dejaría de ser válida).
     */
    @Transactional
    public Usuario actualizar(Long id, DatosCuenta datos, String emailActual) {
        Usuario actual = obtener(id);
        boolean esMiCuenta = actual.getEmail().equalsIgnoreCase(emailActual);
        String nuevoEmail = datos.email() == null ? actual.getEmail() : datos.email().trim();

        if (esMiCuenta && !nuevoEmail.equalsIgnoreCase(actual.getEmail())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "No puedes cambiar tu propio correo mientras tienes la sesión iniciada.");
        }
        correoLibre(nuevoEmail, id);
        Usuario.Rol rol = datos.rol() != null ? datos.rol() : actual.getRol();
        if (actual.getRol() == Usuario.Rol.ADMIN && rol != Usuario.Rol.ADMIN) {
            if (esMiCuenta) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                        "No puedes quitarte el rol de administrador a ti mismo.");
            }
            verificarQuedaOtroAdmin();
        }
        if (datos.clave() != null && !datos.clave().isBlank()) {
            validarClave(datos.clave());
            actual.setClave(claves.encode(datos.clave()));
        }
        actual.setLector(lectorParaCuenta(rol, datos.dniLector(), id, actual.getLector()));
        actual.setEmail(nuevoEmail);
        actual.setRol(rol);
        return usuarios.save(actual);
    }

    /** Elimina solo la cuenta: el lector, sus préstamos y reservas se conservan. */
    @Transactional
    public void eliminar(Long id, String emailActual) {
        Usuario usuario = obtener(id);
        if (usuario.getEmail().equalsIgnoreCase(emailActual)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No puedes eliminar tu propia cuenta.");
        }
        if (usuario.getRol() == Usuario.Rol.ADMIN) {
            verificarQuedaOtroAdmin();
        }
        usuarios.delete(usuario);
    }

    // ---- Perfil de la cuenta que inició sesión ----

    @Transactional
    public Perfil perfil(String email) {
        Usuario usuario = obtenerPorEmail(email);
        Lector lector = usuario.getLector();
        if (lector == null) {
            return new Perfil(usuario, null, 0, 0, BigDecimal.ZERO, 0, 0,
                    reglas.getMaxPrestamosActivos(), false, null);
        }
        Long id = lector.getId();
        long vigentes = prestamos.countByLectorIdAndEtapaIn(id, Prestamo.VIGENTES);
        long porRecoger = prestamos.countByLectorIdAndEtapaIn(id, List.of(Prestamo.Etapa.POR_RECOGER));
        long vencidos = prestamos.countByLectorIdAndEtapaAndFechaEstimadaBefore(id, Prestamo.Etapa.ACTIVO, LocalDate.now());
        BigDecimal deuda = prestamos.deudaDeLector(id);
        long reservasActivas = reservas.countByLectorIdAndEstadoIn(id, Reserva.ACTIVAS);
        String motivo = validador.motivoBloqueo(id);
        if (motivo == null) motivo = validador.motivoLimite(id);
        return new Perfil(usuario, lector, vigentes, vencidos, deuda == null ? BigDecimal.ZERO : deuda,
                reservasActivas, porRecoger, reglas.getMaxPrestamosActivos(), motivo == null, motivo);
    }

    /**
     * El lector edita sus nombres, apellidos y teléfono. El DNI solo puede registrarlo él mismo si aún
     * no tiene uno (lectores migrados de cuentas antiguas); después solo el administrador lo corrige.
     */
    @Transactional
    public Lector actualizarPerfil(String email, String nombres, String apellidos, String telefono, String dni) {
        Usuario usuario = obtenerPorEmail(email);
        Lector lector = usuario.getLector();
        if (lector == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Tu cuenta no tiene datos de lector que editar.");
        }
        Lector cambios = new Lector();
        cambios.setNombres(nombres);
        cambios.setApellidos(apellidos);
        cambios.setTelefono(telefono);
        cambios.setCorreo(lector.getCorreo());
        LectorServicio.copiarDatos(cambios, lector);
        if (lector.getDni() == null && dni != null && !dni.isBlank()) {
            lector.setDni(lectorServicio.validarDni(dni, lector.getId()));
        }
        return lectores.save(lector);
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

    /** Correo sin espacios y no usado por otra cuenta (idActual = null al crear). */
    private String correoLibre(String email, Long idActual) {
        String limpio = email == null ? "" : email.trim();
        if (limpio.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "El correo es obligatorio.");
        }
        boolean usado = idActual == null ? usuarios.findByEmail(limpio).isPresent()
                : usuarios.existsByEmailAndIdNot(limpio, idActual);
        if (usado) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ya existe una cuenta con ese correo.");
        }
        return limpio;
    }

    /**
     * Lector que se enlaza a la cuenta: obligatorio para LECTOR (se busca por DNI y no puede tener
     * otra cuenta); una cuenta ADMIN no se enlaza a ningún lector. Al editar sin DNI se conserva el
     * lector actual (caso de un lector migrado que aún no registra su DNI).
     */
    private Lector lectorParaCuenta(Usuario.Rol rol, String dniLector, Long idCuenta, Lector actual) {
        if (rol == Usuario.Rol.ADMIN) return null;
        String dni = dniLector == null ? "" : dniLector.trim();
        if (dni.isEmpty() && actual != null) return actual;
        if (dni.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Indica el DNI del lector al que pertenece la cuenta.");
        }
        Lector lector = lectorServicio.porDni(dni);
        boolean tieneOtra = idCuenta == null ? usuarios.existsByLectorId(lector.getId())
                : usuarios.existsByLectorIdAndIdNot(lector.getId(), idCuenta);
        if (tieneOtra) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Ese lector ya tiene una cuenta.");
        }
        return lector;
    }

    private static Lector conDni(Lector lector, String dni) {
        lector.setDni(dni);
        return lector;
    }

    private void verificarQuedaOtroAdmin() {
        if (usuarios.countByRol(Usuario.Rol.ADMIN) <= 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Debe quedar al menos un administrador en el sistema.");
        }
    }
}
