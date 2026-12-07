package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** Solicitud web → POR_RECOGER → entrega en mostrador / cancelación / expiración. */
@ExtendWith(MockitoExtension.class)
class RetiroMostradorTest {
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
        lenient().when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        lenient().when(libros.findById(10L)).thenReturn(Optional.of(libro));
    }

    private static int estado(ResponseStatusException ex) { return ex.getStatusCode().value(); }

    // ---- Solicitud ----

    @Test
    @DisplayName("Solicitar aparta un ejemplar y deja la solicitud POR_RECOGER con 2 días para recogerla")
    void solicitarQuedaPorRecoger() {
        when(libros.ocupar(10L)).thenReturn(1);
        Prestamo p = servicio.solicitar(10L, 1L, 7, null);
        assertEquals(Prestamo.Etapa.POR_RECOGER, p.getEtapa());
        assertEquals(7, p.getDiasPrestamo());
        assertEquals(hoy, p.getFechaSolicitud());
        assertEquals(hoy.plusDays(2), p.getFechaLimiteRecojo());
        assertNull(p.getFechaPrestamo(), "el préstamo empieza al entregarlo");
        assertNull(p.getFechaEstimada());
        assertEquals("POR_RECOGER", p.getEstado());
        verify(libros).ocupar(10L);
        verify(reservas).cerrarPendiente(1L, 10L);
    }

    @Test
    @DisplayName("Los días del préstamo deben estar entre 1 y el plazo máximo")
    void diasFueraDeRango() {
        for (Integer dias : new Integer[] {null, 0, 15}) {
            var ex = assertThrows(ResponseStatusException.class, () -> servicio.solicitar(10L, 1L, dias, null));
            assertTrue(ex.getReason().contains("entre 1 y 14"));
        }
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Las solicitudes por recoger cuentan para el límite de préstamos")
    void limiteCuentaPorRecoger() {
        when(prestamos.countByLectorIdAndEtapaIn(1L, Prestamo.VIGENTES)).thenReturn(3L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.solicitar(10L, 1L, 7, null));
        assertTrue(ex.getReason().contains("por recoger"));
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Un lector suspendido no puede solicitar")
    void suspendidoNoSolicita() {
        lector.setEstado(Lector.Estado.SUSPENDIDO);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.solicitar(10L, 1L, 7, null));
        assertTrue(ex.getReason().contains("suspendido"));
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("No se solicita un libro que el lector ya tiene en préstamo o por recoger")
    void yaLoTiene() {
        when(prestamos.existsByLectorIdAndLibroIdAndEtapaIn(1L, 10L, Prestamo.VIGENTES)).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> servicio.solicitar(10L, 1L, 7, null));
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Sin ejemplares disponibles la solicitud se rechaza")
    void sinEjemplares() {
        when(libros.ocupar(10L)).thenReturn(0);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.solicitar(10L, 1L, 7, null));
        assertTrue(ex.getReason().contains("No hay ejemplares"));
        verify(prestamos, never()).save(any());
    }

    // ---- Entrega ----

    @Test
    @DisplayName("Entregar: el préstamo empieza hoy y vence hoy + los días elegidos")
    void entregarFijaFechas() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(1));
        solicitud.setFechaSolicitud(hoy.minusDays(1));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        Prestamo p = servicio.entregar(5L);
        assertEquals(Prestamo.Etapa.ACTIVO, p.getEtapa());
        assertEquals(hoy, p.getFechaPrestamo());
        assertEquals(hoy.plusDays(7), p.getFechaEstimada());
        assertNull(p.getFechaLimiteRecojo());
        verify(libros, never()).ocupar(anyLong()); // el ejemplar ya estaba apartado
    }

    @Test
    @DisplayName("Entregar el último día para recoger todavía es válido")
    void entregarUltimoDia() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 3, hoy);
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        assertEquals(Prestamo.Etapa.ACTIVO, servicio.entregar(5L).getEtapa());
    }

    @Test
    @DisplayName("Una solicitud vencida no se entrega: expira y libera el ejemplar")
    void entregarVencida() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.minusDays(1));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.entregar(5L));
        assertTrue(ex.getReason().contains("venció"));
        assertEquals(Prestamo.Etapa.EXPIRADO, solicitud.getEtapa());
        verify(reservas).entregarEjemplarDevuelto(10L);
    }

    @Test
    @DisplayName("No se entrega a un lector suspendido después de solicitar")
    void entregarSuspendido() {
        lector.setEstado(Lector.Estado.SUSPENDIDO);
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(1));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        assertThrows(ResponseStatusException.class, () -> servicio.entregar(5L));
        assertEquals(Prestamo.Etapa.POR_RECOGER, solicitud.getEtapa());
    }

    @Test
    @DisplayName("Al entregar no se vuelve a contar el cupo: la solicitud ya lo ocupaba")
    void entregarConCupoLleno() {
        lenient().when(prestamos.countByLectorIdAndEtapaIn(eq(1L), any())).thenReturn(3L);
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(1));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        assertEquals(Prestamo.Etapa.ACTIVO, servicio.entregar(5L).getEtapa());
    }

    @Test
    @DisplayName("Solo se entregan solicitudes pendientes")
    void entregarNoPendiente() {
        Prestamo activo = Datos.prestamo(5, lector, libro, hoy, hoy.plusDays(7));
        when(prestamos.findById(5L)).thenReturn(Optional.of(activo));
        assertThrows(ResponseStatusException.class, () -> servicio.entregar(5L));
    }

    @Test
    @DisplayName("Entregar una reserva apartada crea el préstamo ACTIVO y completa la reserva")
    void entregarReserva() {
        Reserva reserva = Datos.reserva(8, lector, libro, Reserva.Estado.DISPONIBLE);
        when(reservas.obtener(8L)).thenReturn(reserva);
        Prestamo p = servicio.entregarReserva(8L, 5, null);
        assertEquals(Prestamo.Etapa.ACTIVO, p.getEtapa());
        assertEquals(hoy, p.getFechaPrestamo());
        assertEquals(hoy.plusDays(5), p.getFechaEstimada());
        assertSame(lector, p.getLector());
        verify(reservas).consumirReservaDisponible(1L, 10L);
        verify(libros, never()).ocupar(anyLong());
    }

    @Test
    @DisplayName("Solo se entregan reservas con ejemplar apartado")
    void entregarReservaPendiente() {
        when(reservas.obtener(8L)).thenReturn(Datos.reserva(8, lector, libro, Reserva.Estado.PENDIENTE));
        assertThrows(ResponseStatusException.class, () -> servicio.entregarReserva(8L, 5, null));
        verify(reservas, never()).consumirReservaDisponible(anyLong(), anyLong());
    }

    // ---- Cancelación y expiración ----

    @Test
    @DisplayName("El lector cancela su solicitud y el ejemplar se libera")
    void cancelarPropia() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(2));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        assertEquals(Prestamo.Etapa.CANCELADO, servicio.cancelarSolicitud(5L, 1L).getEtapa());
        verify(reservas).entregarEjemplarDevuelto(10L);
    }

    @Test
    @DisplayName("Un lector no puede cancelar la solicitud de otro")
    void cancelarAjena() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(2));
        when(prestamos.findById(5L)).thenReturn(Optional.of(solicitud));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.cancelarSolicitud(5L, 2L));
        assertEquals(HttpStatus.FORBIDDEN.value(), estado(ex));
        verify(reservas, never()).entregarEjemplarDevuelto(anyLong());
    }

    @Test
    @DisplayName("Un préstamo ya entregado no se cancela")
    void cancelarActivo() {
        Prestamo activo = Datos.prestamo(5, lector, libro, hoy, hoy.plusDays(7));
        when(prestamos.findById(5L)).thenReturn(Optional.of(activo));
        assertThrows(ResponseStatusException.class, () -> servicio.cancelarSolicitud(5L, null));
    }

    @Test
    @DisplayName("Las solicitudes no recogidas a tiempo expiran y liberan su ejemplar")
    void expirar() {
        Prestamo vieja = Datos.solicitud(5, lector, libro, 7, hoy.minusDays(1));
        when(prestamos.findByEtapaAndFechaLimiteRecojoBefore(Prestamo.Etapa.POR_RECOGER, hoy)).thenReturn(List.of(vieja));
        assertEquals(1, servicio.expirarSolicitudes());
        assertEquals(Prestamo.Etapa.EXPIRADO, vieja.getEtapa());
        verify(reservas).entregarEjemplarDevuelto(10L);
    }

    @Test
    @DisplayName("Por entregar con DNI: devuelve el lector, sus solicitudes y sus reservas apartadas")
    void porEntregar() {
        when(lectores.findByDni("00000001")).thenReturn(Optional.of(lector));
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.plusDays(2));
        when(prestamos.porRecoger("00000001")).thenReturn(List.of(solicitud));
        when(reservas.apartadas("00000001")).thenReturn(List.of());
        var resultado = servicio.porEntregar("00000001");
        assertSame(lector, resultado.lector());
        assertEquals(List.of(solicitud), resultado.solicitudes());
        assertEquals(400, estado(assertThrows(ResponseStatusException.class, () -> servicio.porEntregar("123"))));
    }

    // ---- Multas ----

    @Test
    @DisplayName("Las multas solo corren en préstamos entregados")
    void multasSoloEnActivos() {
        Prestamo solicitud = Datos.solicitud(5, lector, libro, 7, hoy.minusDays(10));
        solicitud.setFechaSolicitud(hoy.minusDays(12));
        assertEquals(0, solicitud.getDiasRetraso());
        assertFalse(solicitud.isVencido());
        solicitud.setEtapa(Prestamo.Etapa.EXPIRADO);
        assertEquals(0, solicitud.getDiasRetraso());

        Prestamo atrasado = Datos.prestamo(6, lector, libro, hoy.minusDays(10), hoy.minusDays(3));
        assertEquals(3, atrasado.getDiasRetraso());
        assertTrue(atrasado.isVencido());
        assertEquals("VENCIDO", atrasado.getEstado());
    }
}
