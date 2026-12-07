package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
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

@ExtendWith(MockitoExtension.class)
class ReservaServicioTest {
    @Mock ReservaRepositorio reservas;
    @Mock LibroRepositorio libros;
    @Mock LectorRepositorio lectores;
    @Mock PrestamoRepositorio prestamos;

    ReservaServicio servicio;
    final Lector lector = Datos.lector(1);
    final Lector otroLector = Datos.lector(2);
    final Libro agotado = Datos.libro(10, 1, 0);

    @BeforeEach
    void preparar() {
        ReglasPrestamo reglas = Datos.reglas();
        servicio = new ReservaServicio(reservas, libros, lectores, prestamos,
                new ValidadorLector(prestamos, lectores, reglas), reglas);
        lenient().when(reservas.save(any(Reserva.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("No se puede reservar un libro con ejemplares disponibles")
    void rechazaSiHayEjemplares() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 2, 1)));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.reservar(10L, 1L));
        assertTrue(ex.getReason().contains("solicita el préstamo"));
    }

    @Test
    @DisplayName("Reserva de un libro agotado: queda PENDIENTE con su posición en la cola")
    void reservaCorrecta() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(agotado));
        when(reservas.countByLibroIdAndEstadoAndFechaReservaBefore(eq(10L), eq(Reserva.Estado.PENDIENTE), any()))
                .thenReturn(2L);
        Reserva r = servicio.reservar(10L, 1L);
        assertEquals(Reserva.Estado.PENDIENTE, r.getEstado());
        assertEquals(3, r.getPosicion());
    }

    @Test
    @DisplayName("No permite reservar dos veces el mismo libro")
    void rechazaDuplicada() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(agotado));
        when(reservas.existsByLectorIdAndLibroIdAndEstadoIn(1L, 10L, Reserva.ACTIVAS)).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> servicio.reservar(10L, 1L));
    }

    @Test
    @DisplayName("Un lector con préstamos vencidos no puede reservar")
    void rechazaConVencidos() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(agotado));
        when(prestamos.countByLectorIdAndEtapaAndFechaEstimadaBefore(eq(1L), eq(Prestamo.Etapa.ACTIVO), any()))
                .thenReturn(2L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.reservar(10L, 1L));
        assertTrue(ex.getReason().contains("2 préstamos vencidos"));
    }

    @Test
    @DisplayName("Ejemplar devuelto con cola: se aparta para el primero y no vuelve al estante")
    void devueltoConCola() {
        Reserva primera = Datos.reserva(7, lector, agotado, Reserva.Estado.PENDIENTE);
        when(reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(10L, Reserva.Estado.PENDIENTE))
                .thenReturn(Optional.of(primera));
        servicio.entregarEjemplarDevuelto(10L);
        assertEquals(Reserva.Estado.DISPONIBLE, primera.getEstado());
        assertEquals(LocalDate.now().plusDays(3), primera.getFechaLimite());
        verify(libros, never()).liberar(anyLong());
    }

    @Test
    @DisplayName("Ejemplar devuelto sin cola: vuelve al estante")
    void devueltoSinCola() {
        when(reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(10L, Reserva.Estado.PENDIENTE))
                .thenReturn(Optional.empty());
        servicio.entregarEjemplarDevuelto(10L);
        verify(libros).liberar(10L);
    }

    @Test
    @DisplayName("Cancelar una reserva con ejemplar apartado lo pasa al siguiente de la cola")
    void cancelarPasaAlSiguiente() {
        Reserva mia = Datos.reserva(7, lector, agotado, Reserva.Estado.DISPONIBLE);
        Reserva siguiente = Datos.reserva(8, otroLector, agotado, Reserva.Estado.PENDIENTE);
        when(reservas.findById(7L)).thenReturn(Optional.of(mia));
        when(reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(10L, Reserva.Estado.PENDIENTE))
                .thenReturn(Optional.of(siguiente));
        servicio.cancelar(7L, 1L);
        assertEquals(Reserva.Estado.CANCELADA, mia.getEstado());
        assertEquals(Reserva.Estado.DISPONIBLE, siguiente.getEstado());
        verify(libros, never()).liberar(anyLong());
    }

    @Test
    @DisplayName("Un lector no puede cancelar la reserva de otro")
    void cancelarAjena() {
        Reserva ajena = Datos.reserva(7, otroLector, agotado, Reserva.Estado.PENDIENTE);
        when(reservas.findById(7L)).thenReturn(Optional.of(ajena));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.cancelar(7L, 1L));
        assertEquals(HttpStatus.FORBIDDEN.value(), ex.getStatusCode().value());
    }

    @Test
    @DisplayName("Una reserva apartada que no se retiró a tiempo expira y libera el ejemplar")
    void expiraReserva() {
        Reserva vencida = Datos.reserva(7, lector, agotado, Reserva.Estado.DISPONIBLE);
        vencida.setFechaLimite(LocalDate.now().minusDays(1));
        when(reservas.findByEstadoAndFechaLimiteBefore(eq(Reserva.Estado.DISPONIBLE), any()))
                .thenReturn(List.of(vencida));
        when(reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(10L, Reserva.Estado.PENDIENTE))
                .thenReturn(Optional.empty());
        assertEquals(1, servicio.expirarVencidas());
        assertEquals(Reserva.Estado.EXPIRADA, vencida.getEstado());
        verify(libros).liberar(10L);
    }

    @Test
    @DisplayName("Al aumentar el inventario, los ejemplares nuevos atienden primero la cola")
    void nuevosEjemplaresAtiendenCola() {
        Libro libro = Datos.libro(10, 3, 2);
        Reserva primera = Datos.reserva(7, lector, libro, Reserva.Estado.PENDIENTE);
        when(reservas.findFirstByLibroIdAndEstadoOrderByFechaReservaAscIdAsc(10L, Reserva.Estado.PENDIENTE))
                .thenReturn(Optional.of(primera), Optional.empty());
        servicio.apartarEjemplaresLibres(libro);
        assertEquals(1, libro.getEjemplaresDisponibles());
        assertTrue(libro.isDisponible());
        assertEquals(Reserva.Estado.DISPONIBLE, primera.getEstado());
    }
    @Test
    @DisplayName("Un lector suspendido no puede reservar")
    void suspendidoNoReserva() {
        lector.setEstado(Lector.Estado.SUSPENDIDO);
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(agotado));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.reservar(10L, 1L));
        assertTrue(ex.getReason().contains("suspendido"));
        verify(reservas, never()).save(any());
    }

    @Test
    @DisplayName("No se reserva un libro que el lector ya tiene por recoger")
    void rechazaSiLoTienePorRecoger() {
        when(lectores.findById(1L)).thenReturn(Optional.of(lector));
        when(libros.findById(10L)).thenReturn(Optional.of(agotado));
        when(prestamos.existsByLectorIdAndLibroIdAndEtapaIn(1L, 10L, Prestamo.VIGENTES)).thenReturn(true);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.reservar(10L, 1L));
        assertTrue(ex.getReason().contains("por recoger"));
    }
}
