package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Usuario;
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

@ExtendWith(MockitoExtension.class)
class UsuarioServicioTest {
    @Mock UsuarioRepositorio usuarios;
    @Mock PrestamoRepositorio prestamos;
    @Mock ReservaRepositorio reservas;

    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    UsuarioServicio servicio;

    @BeforeEach
    void preparar() {
        ReglasPrestamo reglas = Datos.reglas();
        servicio = new UsuarioServicio(usuarios, encoder, prestamos, reservas,
                new ValidadorLector(prestamos, usuarios, reglas), reglas);
        lenient().when(usuarios.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
    }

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
    @DisplayName("Un lector con historial de préstamos no se elimina y se explica por qué")
    void noEliminarConHistorial() {
        Usuario lector = Datos.lector(3);
        when(usuarios.findById(3L)).thenReturn(Optional.of(lector));
        when(prestamos.countByUsuarioId(3L)).thenReturn(2L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(3L, "admin1@biblioteca.local"));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("2 préstamos registrados"));
    }

    @Test
    @DisplayName("Un lector sin historial se elimina")
    void eliminarLectorSinHistorial() {
        Usuario lector = Datos.lector(3);
        when(usuarios.findById(3L)).thenReturn(Optional.of(lector));
        servicio.eliminar(3L, "admin1@biblioteca.local");
        verify(usuarios).delete(lector);
    }

    @Test
    @DisplayName("Un administrador no puede quitarse a sí mismo el rol")
    void noQuitarsePropioRol() {
        Usuario yo = Datos.admin(1);
        when(usuarios.findById(1L)).thenReturn(Optional.of(yo));
        Usuario cambios = Datos.admin(1);
        cambios.setRol(Usuario.Rol.LECTOR);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.actualizar(1L, cambios, yo.getEmail()));
        assertTrue(ex.getReason().contains("quitarte el rol"));
    }

    @Test
    @DisplayName("No se puede convertir en lector al último administrador")
    void noDegradarUltimoAdmin() {
        Usuario admin = Datos.admin(2);
        when(usuarios.findById(2L)).thenReturn(Optional.of(admin));
        when(usuarios.countByRol(Usuario.Rol.ADMIN)).thenReturn(1L);
        Usuario cambios = Datos.admin(2);
        cambios.setRol(Usuario.Rol.LECTOR);
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(2L, cambios, "otro@correo.com"));
    }

    @Test
    @DisplayName("La contraseña debe tener al menos 8 caracteres")
    void claveCorta() {
        Usuario nuevo = Datos.lector(9);
        nuevo.setId(null);
        nuevo.setClave("1234567");
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(nuevo));
        assertTrue(ex.getReason().contains("8 caracteres"));
    }

    @Test
    @DisplayName("Crear un usuario cifra la contraseña")
    void crearCifraClave() {
        Usuario nuevo = Datos.lector(9);
        nuevo.setId(null);
        nuevo.setClave("claveSegura1");
        Usuario creado = servicio.crear(nuevo);
        assertNotEquals("claveSegura1", creado.getClave());
        assertTrue(encoder.matches("claveSegura1", creado.getClave()));
    }

    @Test
    @DisplayName("El código se genera automáticamente según el rol, aunque se envíe otro")
    void codigoAutomatico() {
        Usuario lector = Datos.lector(9);
        lector.setId(null);
        lector.setCodigo("MANUAL-1");
        lector.setClave("claveSegura1");
        assertTrue(servicio.crear(lector).getCodigo().matches("LEC-[0-9A-F]{8}"));

        Usuario admin = Datos.admin(10);
        admin.setId(null);
        admin.setCodigo(null);
        admin.setClave("claveSegura1");
        assertTrue(servicio.crear(admin).getCodigo().matches("ADM-[0-9A-F]{8}"));
    }

    @Test
    @DisplayName("Editar un usuario no cambia su código")
    void editarNoCambiaCodigo() {
        Usuario lector = Datos.lector(3);
        when(usuarios.findById(3L)).thenReturn(Optional.of(lector));
        Usuario cambios = Datos.lector(3);
        cambios.setNombre("Ana María");
        cambios.setCodigo("OTRO-999");
        Usuario r = servicio.actualizar(3L, cambios, "admin1@biblioteca.local");
        assertEquals("LEC-3", r.getCodigo());
        assertEquals("Ana María", r.getNombre());
    }

    @Test
    @DisplayName("Un lector no puede crearse sin DNI ni con un DNI mal escrito")
    void dniObligatorioYValido() {
        Usuario sinDni = Datos.lector(9);
        sinDni.setId(null);
        sinDni.setDni(null);
        sinDni.setClave("claveSegura1");
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(sinDni));
        assertTrue(ex.getReason().contains("DNI es obligatorio"));

        Usuario dniCorto = Datos.lector(9);
        dniCorto.setId(null);
        dniCorto.setDni("1234");
        dniCorto.setClave("claveSegura1");
        ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(dniCorto));
        assertTrue(ex.getReason().contains("8 dígitos"));
    }

    @Test
    @DisplayName("No se permiten dos cuentas con el mismo DNI")
    void dniUnico() {
        when(usuarios.existsByDni("00000009")).thenReturn(true);
        Usuario repetido = Datos.lector(9);
        repetido.setId(null);
        repetido.setClave("claveSegura1");
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(repetido));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("mismo DNI") || ex.getReason().contains("ese DNI"));
    }

    @Test
    @DisplayName("Al editar, el DNI no puede quedar repetido con otra cuenta")
    void dniUnicoAlEditar() {
        when(usuarios.findById(3L)).thenReturn(Optional.of(Datos.lector(3)));
        when(usuarios.existsByDniAndIdNot("12345678", 3L)).thenReturn(true);
        Usuario cambios = Datos.lector(3);
        cambios.setDni("12345678");
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(3L, cambios, "admin1@biblioteca.local"));
    }

    @Test
    @DisplayName("El administrador puede no tener DNI")
    void adminSinDni() {
        Usuario admin = Datos.admin(10);
        admin.setId(null);
        admin.setDni(null);
        admin.setClave("claveSegura1");
        assertNull(servicio.crear(admin).getDni());
    }

    @Test
    @DisplayName("Una cuenta antigua sin DNI puede registrarlo una vez desde su perfil, pero no cambiarlo")
    void dniDesdePerfil() {
        Usuario antiguo = Datos.lector(5);
        antiguo.setDni(null);
        when(usuarios.findByEmail(antiguo.getEmail())).thenReturn(Optional.of(antiguo));
        servicio.actualizarPerfil(antiguo.getEmail(), "Ana", "Pérez", "87654321");
        assertEquals("87654321", antiguo.getDni());
        servicio.actualizarPerfil(antiguo.getEmail(), "Ana", "Pérez", "11111111");
        assertEquals("87654321", antiguo.getDni());
    }

    @Test
    @DisplayName("Un lector sin DNI no puede pedir libros")
    void lectorSinDniBloqueado() {
        Usuario antiguo = Datos.lector(5);
        antiguo.setDni(null);
        when(usuarios.findByEmail(antiguo.getEmail())).thenReturn(Optional.of(antiguo));
        when(usuarios.findById(5L)).thenReturn(Optional.of(antiguo));
        var perfil = servicio.perfil(antiguo.getEmail());
        assertFalse(perfil.puedePedirPrestamos());
        assertTrue(perfil.motivoBloqueo().contains("DNI"));
    }

    @Test
    @DisplayName("Cambiar la contraseña exige la actual correcta")
    void cambiarClave() {
        Usuario yo = Datos.lector(1);
        yo.setClave(encoder.encode("claveVieja1"));
        when(usuarios.findByEmail(yo.getEmail())).thenReturn(Optional.of(yo));
        assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarClave(yo.getEmail(), "incorrecta", "claveNueva1"));
        servicio.cambiarClave(yo.getEmail(), "claveVieja1", "claveNueva1");
        assertTrue(encoder.matches("claveNueva1", yo.getClave()));
    }

    @Test
    @DisplayName("El perfil explica por qué un lector no puede pedir libros")
    void perfilConBloqueo() {
        Usuario yo = Datos.lector(1);
        when(usuarios.findByEmail(yo.getEmail())).thenReturn(Optional.of(yo));
        when(prestamos.countByUsuarioIdAndFechaDevolucionIsNull(1L)).thenReturn(3L);
        var perfil = servicio.perfil(yo.getEmail());
        assertFalse(perfil.puedePedirPrestamos());
        assertTrue(perfil.motivoBloqueo().contains("límite"));
    }
}
