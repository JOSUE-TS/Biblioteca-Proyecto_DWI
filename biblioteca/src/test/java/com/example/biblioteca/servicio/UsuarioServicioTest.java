package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.biblioteca.dto.DatosCuenta;
import com.example.biblioteca.dto.DatosRegistro;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

/** Cuentas de acceso, registro web y perfil. */
@ExtendWith(MockitoExtension.class)
class UsuarioServicioTest {
    @Mock UsuarioRepositorio usuarios;
    @Mock LectorRepositorio lectores;
    @Mock PrestamoRepositorio prestamos;
    @Mock ReservaRepositorio reservas;

    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    UsuarioServicio servicio;

    @BeforeEach
    void preparar() {
        ReglasPrestamo reglas = Datos.reglas();
        servicio = new UsuarioServicio(usuarios, lectores, new LectorServicio(lectores, usuarios), encoder,
                prestamos, reservas, new ValidadorLector(prestamos, lectores, reglas), reglas);
        lenient().when(usuarios.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(lectores.save(any(Lector.class))).thenAnswer(i -> {
            Lector l = i.getArgument(0);
            if (l.getId() == null) l.setId(99L);
            return l;
        });
    }

    private static DatosRegistro registro(String dni, String email) {
        return new DatosRegistro("María", "Quispe", dni, "999888777", email, "claveSegura1");
    }

    // ---- Administración de cuentas ----

    @Test
    @DisplayName("Un administrador no puede eliminar su propia cuenta")
    void noEliminarseASiMismo() {
        Usuario yo = Datos.admin(1);
        when(usuarios.findById(1L)).thenReturn(Optional.of(yo));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(1L, yo.getEmail()));
        assertTrue(ex.getReason().contains("propia cuenta"));
        verify(usuarios, never()).delete(any());
    }

    @Test
    @DisplayName("No se puede eliminar al último administrador")
    void noEliminarUltimoAdmin() {
        Usuario otroAdmin = Datos.admin(2);
        when(usuarios.findById(2L)).thenReturn(Optional.of(otroAdmin));
        when(usuarios.countByRol(Usuario.Rol.ADMIN)).thenReturn(1L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(2L, "otro@correo.com"));
        assertTrue(ex.getReason().contains("al menos un administrador"));
    }

    @Test
    @DisplayName("Eliminar la cuenta de un lector conserva al lector y su historial")
    void eliminarCuentaConservaLector() {
        Usuario cuenta = Datos.cuenta(3, Datos.lector(3));
        when(usuarios.findById(3L)).thenReturn(Optional.of(cuenta));
        servicio.eliminar(3L, "admin1@biblioteca.local");
        verify(usuarios).delete(cuenta);
        verify(lectores, never()).delete(any());
        verifyNoInteractions(prestamos, reservas);
    }

    @Test
    @DisplayName("Un administrador no puede quitarse a sí mismo el rol")
    void noQuitarsePropioRol() {
        Usuario yo = Datos.admin(1);
        when(usuarios.findById(1L)).thenReturn(Optional.of(yo));
        var cambios = new DatosCuenta(yo.getEmail(), null, Usuario.Rol.LECTOR, "00000001");
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.actualizar(1L, cambios, yo.getEmail()));
        assertTrue(ex.getReason().contains("quitarte el rol"));
    }

    @Test
    @DisplayName("No se puede convertir en lector al último administrador")
    void noDegradarUltimoAdmin() {
        Usuario admin = Datos.admin(2);
        when(usuarios.findById(2L)).thenReturn(Optional.of(admin));
        when(usuarios.countByRol(Usuario.Rol.ADMIN)).thenReturn(1L);
        var cambios = new DatosCuenta(admin.getEmail(), null, Usuario.Rol.LECTOR, "00000002");
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(2L, cambios, "otro@correo.com"));
    }

    @Test
    @DisplayName("La contraseña debe tener al menos 8 caracteres")
    void claveCorta() {
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(new DatosCuenta("nuevo@correo.com", "1234567", Usuario.Rol.ADMIN, null)));
        assertTrue(ex.getReason().contains("8 caracteres"));
    }

    @Test
    @DisplayName("Crear una cuenta cifra la contraseña; una cuenta ADMIN no se enlaza a un lector")
    void crearCifraClave() {
        Usuario creado = servicio.crear(new DatosCuenta("nuevo@correo.com", "claveSegura1", Usuario.Rol.ADMIN, "12345678"));
        assertNotEquals("claveSegura1", creado.getClave());
        assertTrue(encoder.matches("claveSegura1", creado.getClave()));
        assertNull(creado.getLector());
    }

    @Test
    @DisplayName("Una cuenta LECTOR se enlaza al lector indicado por DNI")
    void cuentaLectorPorDni() {
        Lector lector = Datos.lector(5);
        when(lectores.findByDni("00000005")).thenReturn(Optional.of(lector));
        Usuario creado = servicio.crear(new DatosCuenta("ana@correo.com", "claveSegura1", Usuario.Rol.LECTOR, "00000005"));
        assertSame(lector, creado.getLector());
    }

    @Test
    @DisplayName("Una cuenta LECTOR exige DNI de un lector que exista y no tenga otra cuenta")
    void cuentaLectorRequiereLectorLibre() {
        var sinDni = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(new DatosCuenta("a@correo.com", "claveSegura1", Usuario.Rol.LECTOR, " ")));
        assertTrue(sinDni.getReason().contains("DNI del lector"));

        when(lectores.findByDni("11111111")).thenReturn(Optional.empty());
        var noExiste = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(new DatosCuenta("a@correo.com", "claveSegura1", Usuario.Rol.LECTOR, "11111111")));
        assertEquals(HttpStatus.NOT_FOUND.value(), noExiste.getStatusCode().value());

        Lector conCuenta = Datos.lector(6);
        when(lectores.findByDni("00000006")).thenReturn(Optional.of(conCuenta));
        when(usuarios.existsByLectorId(6L)).thenReturn(true);
        var ocupado = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(new DatosCuenta("a@correo.com", "claveSegura1", Usuario.Rol.LECTOR, "00000006")));
        assertEquals(HttpStatus.CONFLICT.value(), ocupado.getStatusCode().value());
    }

    @Test
    @DisplayName("No se crean dos cuentas con el mismo correo")
    void correoUnico() {
        when(usuarios.findByEmail("repetido@correo.com")).thenReturn(Optional.of(Datos.admin(1)));
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(new DatosCuenta("repetido@correo.com", "claveSegura1", Usuario.Rol.ADMIN, null)));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());
    }

    // ---- Registro web ----

    @Test
    @DisplayName("Registro web con un DNI nuevo: crea el lector (ACTIVO, LEC-XXXXXXXX) y la cuenta enlazada")
    void registroCreaLector() {
        when(lectores.findByDni("44556677")).thenReturn(Optional.empty());
        Usuario cuenta = servicio.registrar(registro("44556677", "maria@correo.com"));
        Lector lector = cuenta.getLector();
        assertNotNull(lector);
        assertEquals("44556677", lector.getDni());
        assertEquals("María", lector.getNombres());
        assertEquals("maria@correo.com", lector.getCorreo());
        assertEquals(Lector.Estado.ACTIVO, lector.getEstado());
        assertTrue(lector.getCodigo().matches("LEC-[0-9A-F]{8}"));
        assertEquals(Usuario.Rol.LECTOR, cuenta.getRol());
        assertTrue(encoder.matches("claveSegura1", cuenta.getClave()));
    }

    @Test
    @DisplayName("Registro web de un lector registrado en mostrador sin cuenta: se enlaza a él y conserva sus datos")
    void registroEnlazaLectorExistente() {
        Lector mostrador = Datos.lector(7);
        mostrador.setNombres("Rosa");
        mostrador.setCorreo(null);
        when(lectores.findByDni("00000007")).thenReturn(Optional.of(mostrador));
        when(usuarios.existsByLectorId(7L)).thenReturn(false);

        Usuario cuenta = servicio.registrar(registro("00000007", "rosa@correo.com"));

        assertSame(mostrador, cuenta.getLector());
        assertEquals("Rosa", mostrador.getNombres(), "no se reemplazan los datos del mostrador");
        assertEquals("rosa@correo.com", mostrador.getCorreo());
        verify(lectores, never()).existsByDni(any());
    }

    @Test
    @DisplayName("Registro web con un DNI que ya tiene cuenta: 409")
    void registroDniConCuenta() {
        Lector lector = Datos.lector(8);
        when(lectores.findByDni("00000008")).thenReturn(Optional.of(lector));
        when(usuarios.existsByLectorId(8L)).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.registrar(registro("00000008", "otra@correo.com")));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());
        verify(usuarios, never()).save(any());
    }

    @Test
    @DisplayName("Registro web: si en mostrador se registró otro correo, no se enlaza")
    void registroCorreoDistinto() {
        Lector lector = Datos.lector(9); // correo lector9@correo.com
        when(lectores.findByDni("00000009")).thenReturn(Optional.of(lector));
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.registrar(registro("00000009", "intruso@correo.com")));
        assertTrue(ex.getReason().contains("otro correo"));
        verify(usuarios, never()).save(any());
    }

    // ---- Sesión y perfil ----

    @Test
    @DisplayName("Una cuenta sin lector no puede usar las funciones de lector")
    void cuentaSinLector() {
        Usuario admin = Datos.admin(1);
        when(usuarios.findByEmail(admin.getEmail())).thenReturn(Optional.of(admin));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.lectorIdDe(admin.getEmail()));
        assertTrue(ex.getReason().contains("no está enlazada"));
    }

    @Test
    @DisplayName("Un lector migrado sin DNI puede registrarlo una vez desde su perfil, pero no cambiarlo")
    void dniDesdePerfil() {
        Lector antiguo = Datos.lector(5);
        antiguo.setDni(null);
        Usuario cuenta = Datos.cuenta(5, antiguo);
        when(usuarios.findByEmail(cuenta.getEmail())).thenReturn(Optional.of(cuenta));
        servicio.actualizarPerfil(cuenta.getEmail(), "Ana", "Pérez", "987654321", "87654321");
        assertEquals("87654321", antiguo.getDni());
        assertEquals("987654321", antiguo.getTelefono());
        servicio.actualizarPerfil(cuenta.getEmail(), "Ana", "Pérez", null, "11111111");
        assertEquals("87654321", antiguo.getDni());
    }

    @Test
    @DisplayName("Un lector sin DNI no puede pedir libros")
    void lectorSinDniBloqueado() {
        Lector antiguo = Datos.lector(5);
        antiguo.setDni(null);
        Usuario cuenta = Datos.cuenta(5, antiguo);
        when(usuarios.findByEmail(cuenta.getEmail())).thenReturn(Optional.of(cuenta));
        when(lectores.findById(5L)).thenReturn(Optional.of(antiguo));
        var perfil = servicio.perfil(cuenta.getEmail());
        assertFalse(perfil.puedePedirPrestamos());
        assertTrue(perfil.motivoBloqueo().contains("DNI"));
    }

    @Test
    @DisplayName("Cambiar la contraseña exige la actual correcta")
    void cambiarClave() {
        Usuario yo = Datos.cuenta(1, Datos.lector(1));
        yo.setClave(encoder.encode("claveVieja1"));
        when(usuarios.findByEmail(yo.getEmail())).thenReturn(Optional.of(yo));
        assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarClave(yo.getEmail(), "incorrecta", "claveNueva1"));
        servicio.cambiarClave(yo.getEmail(), "claveVieja1", "claveNueva1");
        assertTrue(encoder.matches("claveNueva1", yo.getClave()));
    }

    @Test
    @DisplayName("El perfil explica por qué un lector no puede pedir libros (las solicitudes por recoger cuentan)")
    void perfilConBloqueo() {
        Lector lector = Datos.lector(1);
        Usuario yo = Datos.cuenta(1, lector);
        when(usuarios.findByEmail(yo.getEmail())).thenReturn(Optional.of(yo));
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(prestamos.countByLectorIdAndEtapaIn(eq(1L), eq(Prestamo.VIGENTES))).thenReturn(3L);
        var perfil = servicio.perfil(yo.getEmail());
        assertFalse(perfil.puedePedirPrestamos());
        assertTrue(perfil.motivoBloqueo().contains("límite"));
        assertEquals(3, perfil.prestamosActivos());
    }
}
