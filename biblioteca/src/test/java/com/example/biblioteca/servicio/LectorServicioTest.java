package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Registro de lectores en mostrador, DNI único y suspensión. */
@ExtendWith(MockitoExtension.class)
class LectorServicioTest {
    @Mock LectorRepositorio lectores;
    @Mock UsuarioRepositorio usuarios;
    LectorServicio servicio;

    @BeforeEach
    void preparar() {
        servicio = new LectorServicio(lectores, usuarios);
        lenient().when(lectores.save(any(Lector.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static Lector datos(String dni) {
        Lector l = new Lector();
        l.setNombres("  Rosa ");
        l.setApellidos("Huamán");
        l.setDni(dni);
        l.setTelefono("987 654 321");
        l.setCorreo(" ");
        return l;
    }

    private static int estado(ResponseStatusException ex) { return ex.getStatusCode().value(); }

    @Test
    @DisplayName("Registrar en mostrador: lector ACTIVO con código LEC-XXXXXXXX y datos limpios")
    void crear() {
        Lector nuevo = servicio.crear(datos("12345678"));
        assertEquals(Lector.Estado.ACTIVO, nuevo.getEstado());
        assertTrue(nuevo.getCodigo().matches("LEC-[0-9A-F]{8}"));
        assertEquals("Rosa", nuevo.getNombres());
        assertEquals("12345678", nuevo.getDni());
        assertNull(nuevo.getCorreo(), "un correo vacío se guarda como null");
    }

    @Test
    @DisplayName("El DNI es obligatorio y de 8 dígitos")
    void dniInvalido() {
        assertEquals(400, estado(assertThrows(ResponseStatusException.class, () -> servicio.crear(datos(null)))));
        assertEquals(400, estado(assertThrows(ResponseStatusException.class, () -> servicio.crear(datos("1234567")))));
        assertEquals(400, estado(assertThrows(ResponseStatusException.class, () -> servicio.crear(datos("1234567A")))));
        verify(lectores, never()).save(any());
    }

    @Test
    @DisplayName("No se registran dos lectores con el mismo DNI")
    void dniUnico() {
        when(lectores.existsByDni("12345678")).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(datos("12345678")));
        assertEquals(HttpStatus.CONFLICT.value(), estado(ex));
    }

    @Test
    @DisplayName("Al editar, el DNI puede quedarse igual pero no repetir el de otro lector")
    void editarDni() {
        Lector actual = Datos.lector(4);
        when(lectores.findById(4L)).thenReturn(Optional.of(actual));
        when(lectores.existsByDniAndIdNot("00000004", 4L)).thenReturn(false);
        Lector editado = servicio.actualizar(4L, datos("00000004"));
        assertEquals("Rosa", editado.getNombres());
        assertEquals("LEC-00000004", editado.getCodigo(), "el código no cambia");

        when(lectores.existsByDniAndIdNot("99999999", 4L)).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.actualizar(4L, datos("99999999")));
        assertEquals(HttpStatus.CONFLICT.value(), estado(ex));
    }

    @Test
    @DisplayName("Nombres y apellidos obligatorios; teléfono con formato válido")
    void datosObligatorios() {
        Lector sinNombre = datos("12345678");
        sinNombre.setNombres(" ");
        assertThrows(ResponseStatusException.class, () -> servicio.crear(sinNombre));
        Lector telefonoMalo = datos("12345678");
        telefonoMalo.setTelefono("llamar");
        assertThrows(ResponseStatusException.class, () -> servicio.crear(telefonoMalo));
    }

    @Test
    @DisplayName("Suspender y reactivar a un lector")
    void suspenderYActivar() {
        Lector lector = Datos.lector(2);
        when(lectores.findById(2L)).thenReturn(Optional.of(lector));
        assertTrue(servicio.cambiarEstado(2L, Lector.Estado.SUSPENDIDO).isSuspendido());
        var repetido = assertThrows(ResponseStatusException.class,
                () -> servicio.cambiarEstado(2L, Lector.Estado.SUSPENDIDO));
        assertTrue(repetido.getReason().contains("ya está suspendido"));
        assertFalse(servicio.cambiarEstado(2L, Lector.Estado.ACTIVO).isSuspendido());
    }

    @Test
    @DisplayName("Buscar por DNI: 400 con formato inválido, 404 si no existe")
    void porDni() {
        assertEquals(400, estado(assertThrows(ResponseStatusException.class, () -> servicio.porDni("12"))));
        when(lectores.findByDni("11112222")).thenReturn(Optional.empty());
        assertEquals(404, estado(assertThrows(ResponseStatusException.class, () -> servicio.porDni("11112222"))));
        Lector lector = Datos.lector(3);
        when(lectores.findByDni("00000003")).thenReturn(Optional.of(lector));
        assertSame(lector, servicio.porDni(" 00000003 "));
    }
}
