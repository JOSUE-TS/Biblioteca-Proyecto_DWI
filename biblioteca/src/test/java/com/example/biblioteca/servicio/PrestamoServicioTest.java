package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.LectorRepositorio;
import java.math.BigDecimal;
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

@ExtendWith(MockitoExtension.class)
class PrestamoServicioTest {
    @Mock PrestamoRepositorio prestamos;
    @Mock LibroRepositorio libros;
    @Mock LectorRepositorio lectores;
    @Mock ReservaServicio reservas;

    PrestamoServicio servicio;
    final LocalDate hoy = LocalDate.now();
    final Lector lector = Datos.lector(1);
    final Libro libro = Datos.libro(10, 2, 1);

    @BeforeEach
    void preparar() {
        ReglasPrestamo reglas = Datos.reglas();
        servicio = new PrestamoServicio(prestamos, libros, lectores, reservas,
                new ValidadorLector(prestamos, lectores, reglas), reglas);
        lenient().when(prestamos.save(any(Prestamo.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void lectorYLibroExisten() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(libro));
    }

    private HttpStatus estadoDe(ResponseStatusException ex) {
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    @Test
    @DisplayName("No permite una fecha de devolución mayor al plazo máximo")
    void rechazaFechaMayorAlPlazo() {
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.crear(10L, 1L, hoy.plusDays(15), null));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("14 días"));
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Acepta exactamente el último día del plazo")
    void aceptaUltimoDiaDelPlazo() {
        lectorYLibroExisten();
        when(libros.ocupar(10L)).thenReturn(1);
        Prestamo p = servicio.crear(10L, 1L, hoy.plusDays(14), null);
        assertEquals(hoy.plusDays(14), p.getFechaEstimada());
    }

    @Test
    @DisplayName("No permite una fecha de devolución anterior a hoy")
    void rechazaFechaPasada() {
        assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.minusDays(1), null));
    }

    @Test
    @DisplayName("Bloquea al lector que alcanzó el límite de préstamos activos")
    void rechazaPorLimite() {
        lectorYLibroExisten();
        when(prestamos.countByLectorIdAndEtapaIn(eq(1L), anyCollection())).thenReturn(3L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.plusDays(7), null));
        assertTrue(ex.getReason().contains("límite de 3"));
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Bloquea al lector con préstamos vencidos")
    void rechazaConVencidos() {
        lectorYLibroExisten();
        when(prestamos.countByLectorIdAndEtapaAndFechaEstimadaBefore(1L, Prestamo.Etapa.ACTIVO, hoy)).thenReturn(1L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.plusDays(7), null));
        assertTrue(ex.getReason().contains("vencido"));
    }

    @Test
    @DisplayName("Bloquea al lector con multas pendientes")
    void rechazaConMultas() {
        lectorYLibroExisten();
        when(prestamos.deudaDeLector(1L)).thenReturn(new BigDecimal("5.00"));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.plusDays(7), null));
        assertTrue(ex.getReason().contains("S/ 5.00"));
    }

    @Test
    @DisplayName("No presta dos ejemplares del mismo libro al mismo lector")
    void rechazaMismoLibro() {
        lectorYLibroExisten();
        when(prestamos.existsByLectorIdAndLibroIdAndEtapaIn(eq(1L), eq(10L), anyCollection())).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.plusDays(7), null));
        assertTrue(ex.getReason().contains("ya tiene un ejemplar"));
    }

    @Test
    @DisplayName("Sin ejemplares sugiere reservar")
    void sinEjemplaresSugiereReservar() {
        lectorYLibroExisten();
        when(libros.ocupar(10L)).thenReturn(0);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(10L, 1L, hoy.plusDays(7), null));
        assertTrue(ex.getReason().contains("reservarlo"));
    }

    @Test
    @DisplayName("Entrega el ejemplar apartado por reserva sin descontar otro del estante")
    void usaEjemplarApartado() {
        lectorYLibroExisten();
        when(reservas.consumirReservaDisponible(1L, 10L)).thenReturn(true);
        Prestamo p = servicio.crear(10L, 1L, hoy.plusDays(7), "con reserva");
        assertEquals(lector, p.getLector());
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Préstamo normal: descuenta un ejemplar y cierra la reserva en cola si existía")
    void prestamoCorrecto() {
        lectorYLibroExisten();
        when(libros.ocupar(10L)).thenReturn(1);
        Prestamo p = servicio.crear(10L, 1L, hoy.plusDays(7), null);
        assertEquals(hoy, p.getFechaPrestamo());
        assertEquals("ACTIVO", p.getEstado());
        verify(reservas).cerrarPendiente(1L, 10L);
    }

    @Test
    @DisplayName("Devolución a tiempo: sin multa y el ejemplar pasa a la cola o al estante")
    void devolucionSinMulta() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(3), hoy.plusDays(2));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        Prestamo r = servicio.devolver(5L);
        assertEquals(hoy, r.getFechaDevolucion());
        assertNull(r.getMulta());
        assertFalse(r.isMultaPendiente());
        verify(reservas).entregarEjemplarDevuelto(10L);
    }

    @Test
    @DisplayName("Devolución con 4 días de retraso genera S/ 4.00 de multa")
    void devolucionConMulta() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(18), hoy.minusDays(4));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        Prestamo r = servicio.devolver(5L);
        assertEquals(4, r.getDiasRetraso());
        assertEquals(0, new BigDecimal("4.00").compareTo(r.getMulta()));
        assertTrue(r.isMultaPendiente());
    }

    @Test
    @DisplayName("No registra dos veces la misma devolución")
    void devolucionDuplicada() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(3), hoy.plusDays(2));
        p.setFechaDevolucion(hoy);
        p.setEtapa(Prestamo.Etapa.DEVUELTO);
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        assertThrows(ResponseStatusException.class, () -> servicio.devolver(5L));
        verify(reservas, never()).entregarEjemplarDevuelto(anyLong());
    }

    @Test
    @DisplayName("Registrar el pago de una multa la deja saldada")
    void pagarMulta() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(20), hoy.minusDays(6));
        p.setFechaDevolucion(hoy);
        p.setEtapa(Prestamo.Etapa.DEVUELTO);
        p.setMulta(new BigDecimal("6.00"));
        p.setMultaPagada(false);
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        Prestamo r = servicio.pagarMulta(5L);
        assertTrue(r.isMultaPagada());
        assertFalse(r.isMultaPendiente());
        assertEquals(hoy, r.getFechaPagoMulta());
    }

    @Test
    @DisplayName("No se puede pagar una multa que no existe")
    void pagarSinMulta() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(3), hoy.plusDays(2));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        assertThrows(ResponseStatusException.class, () -> servicio.pagarMulta(5L));
    }

    @Test
    @DisplayName("La renovación no puede superar el plazo contado desde hoy")
    void renovacionLimitada() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(3), hoy.plusDays(2));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(5L, hoy.plusDays(20), null));
        Prestamo r = servicio.actualizar(5L, hoy.plusDays(14), "renovado");
        assertEquals(hoy.plusDays(14), r.getFechaEstimada());
        assertEquals("renovado", r.getObservacion());
    }

    @Test
    @DisplayName("No se elimina un préstamo con multa pendiente")
    void eliminarConMulta() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(20), hoy.minusDays(6));
        p.setFechaDevolucion(hoy);
        p.setEtapa(Prestamo.Etapa.DEVUELTO);
        p.setMulta(new BigDecimal("6.00"));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(5L));
        assertEquals(HttpStatus.CONFLICT, estadoDe(ex));
        verify(prestamos, never()).delete(any());
    }

    @Test
    @DisplayName("Eliminar un préstamo activo devuelve el ejemplar")
    void eliminarActivoDevuelveEjemplar() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(1), hoy.plusDays(5));
        when(prestamos.findById(5L)).thenReturn(Optional.of(p));
        servicio.eliminar(5L);
        verify(prestamos).delete(p);
        verify(reservas).entregarEjemplarDevuelto(10L);
    }

    @Test
    @DisplayName("El estado VENCIDO se calcula según la fecha estimada")
    void estadoVencido() {
        Prestamo p = Datos.prestamo(5, lector, libro, hoy.minusDays(10), hoy.minusDays(1));
        assertTrue(p.isVencido());
        assertEquals("VENCIDO", p.getEstado());
        assertEquals(1, p.getDiasRetraso());
    }
}
