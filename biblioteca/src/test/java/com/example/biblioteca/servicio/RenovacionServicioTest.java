package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.LectorRepositorio;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Reglas de renovación: PUT /prestamos/{id}/renovar y la edición del administrador. */
@ExtendWith(MockitoExtension.class)
class RenovacionServicioTest {
    @Mock PrestamoRepositorio prestamos;
    @Mock LibroRepositorio libros;
    @Mock LectorRepositorio lectores;
    @Mock ReservaServicio reservas;

    PrestamoServicio servicio;
    final LocalDate hoy = LocalDate.now();
    final Lector lector = Datos.lector(1);
    final Libro libro = Datos.libro(10, 2, 0);
    Prestamo prestamo;

    @BeforeEach
    void preparar() {
        ReglasPrestamo reglas = Datos.reglas(); // 14 días de plazo, 2 renovaciones
        servicio = new PrestamoServicio(prestamos, libros, lectores, reservas,
                new ValidadorLector(prestamos, lectores, reglas), reglas);
        lenient().when(prestamos.save(any(Prestamo.class))).thenAnswer(i -> i.getArgument(0));
        prestamo = Datos.prestamo(5, lector, libro, hoy.minusDays(5), hoy.plusDays(3));
        when(prestamos.findById(5L)).thenReturn(Optional.of(prestamo));
    }

    private HttpStatus estadoDe(ResponseStatusException ex) {
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    @Test
    @DisplayName("El lector renueva su préstamo: plazo máximo desde hoy y el contador sube")
    void renuevaPropio() {
        Prestamo r = servicio.renovar(5L, null, 1L);
        assertEquals(hoy.plusDays(14), r.getFechaEstimada());
        assertEquals(1, r.getRenovaciones());
        verify(prestamos).save(prestamo);
    }

    @Test
    @DisplayName("No se renueva más de 2 veces")
    void limiteDeRenovaciones() {
        prestamo.setRenovaciones(2);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, null, 1L));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("máximo de 2"));
        verify(prestamos, never()).save(any());
    }

    @Test
    @DisplayName("La segunda renovación se permite y la tercera no")
    void segundaSiTerceraNo() {
        prestamo.setRenovaciones(1);
        assertEquals(2, servicio.renovar(5L, hoy.plusDays(10), 1L).getRenovaciones());
        assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, hoy.plusDays(14), 1L));
    }

    @Test
    @DisplayName("No se renueva un préstamo vencido")
    void prestamoVencido() {
        prestamo.setFechaEstimada(hoy.minusDays(1));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, null, 1L));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("vencido"));
        assertEquals(0, prestamo.getRenovaciones());
    }

    @Test
    @DisplayName("No se renueva si otros lectores reservaron el libro")
    void libroConReservas() {
        when(reservas.hayEsperandoOtros(10L, 1L)).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, null, 1L));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("reservado"));
    }

    @Test
    @DisplayName("Un lector no puede renovar el préstamo de otro (403)")
    void lectorAjeno() {
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, null, 2L));
        assertEquals(HttpStatus.FORBIDDEN, estadoDe(ex));
        assertEquals(hoy.plusDays(3), prestamo.getFechaEstimada());
    }

    @Test
    @DisplayName("El administrador (usuario null) puede renovar cualquier préstamo")
    void adminRenuevaCualquiera() {
        assertEquals(1, servicio.renovar(5L, null, null).getRenovaciones());
    }

    @Test
    @DisplayName("La nueva fecha no puede superar el plazo desde hoy ni ser anterior a la actual")
    void fechaFueraDeRango() {
        assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, hoy.plusDays(15), 1L));
        assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, hoy.plusDays(2), 1L));
        assertEquals(0, prestamo.getRenovaciones());
    }

    @Test
    @DisplayName("No se renueva un préstamo devuelto")
    void prestamoDevuelto() {
        prestamo.setFechaDevolucion(hoy);
        prestamo.setEtapa(Prestamo.Etapa.DEVUELTO);
        assertThrows(ResponseStatusException.class, () -> servicio.renovar(5L, null, 1L));
    }

    @Test
    @DisplayName("La edición del administrador que extiende la fecha aplica las mismas reglas")
    void edicionAdminAplicaReglas() {
        Prestamo r = servicio.actualizar(5L, hoy.plusDays(10), "renovado");
        assertEquals(1, r.getRenovaciones());

        prestamo.setRenovaciones(2);
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(5L, hoy.plusDays(12), null));
    }

    @Test
    @DisplayName("El administrador no puede poner una fecha pasada (el préstamo quedaría vencido)")
    void edicionAdminFechaPasada() {
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.actualizar(5L, hoy.minusDays(1), null));
        assertTrue(ex.getReason().contains("anterior a hoy"));
    }

    @Test
    @DisplayName("Cambiar solo la observación no cuenta como renovación")
    void soloObservacion() {
        Prestamo r = servicio.actualizar(5L, hoy.plusDays(3), "nota");
        assertEquals("nota", r.getObservacion());
        assertEquals(0, r.getRenovaciones());
    }
}
