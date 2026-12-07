package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.biblioteca.dto.LectorDeudor;
import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.modelo.Categoria;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LectorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Listados paginados: categorías, autores, reservas, historial del lector y tablas de reportes. */
@ExtendWith(MockitoExtension.class)
class PaginacionTest {
    @Mock CategoriaRepositorio categorias;
    @Mock AutorRepositorio autores;
    @Mock ReservaRepositorio reservas;
    @Mock PrestamoRepositorio prestamos;
    @Mock LibroRepositorio libros;
    @Mock LectorRepositorio lectores;
    @Mock LibroServicio libroServicio;

    final ReglasPrestamo reglas = Datos.reglas();

    @Test
    @DisplayName("Pagina.patron: texto en minúsculas entre comodines; vacío si no se busca")
    void patron() {
        assertEquals("%garcía%", Pagina.patron("  García "));
        assertEquals("", Pagina.patron("   "));
        assertEquals("", Pagina.patron(null));
    }

    @Test
    @DisplayName("Categorías: búsqueda por nombre, orden por nombre y tamaño limitado a 50")
    void categorias() {
        var servicio = new CategoriaServicio(categorias, libros);
        Categoria c = new Categoria();
        c.setId(1L);
        c.setNombre("Novela");
        when(categorias.buscar(eq("%nov%"), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(c), i.getArgument(1), 61));

        Pagina<Categoria> p = servicio.buscar("Nov", -3, 500);

        var pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(categorias).buscar(eq("%nov%"), pedido.capture());
        assertEquals(0, pedido.getValue().getPageNumber(), "una página negativa se trata como la primera");
        assertEquals(Pagina.TAMANO_MAXIMO, pedido.getValue().getPageSize());
        assertEquals(Sort.by("nombre", "id"), pedido.getValue().getSort());
        assertEquals(61, p.total());
        assertEquals(2, p.totalPaginas());
        assertEquals(List.of(c), p.contenido());
    }

    @Test
    @DisplayName("Autores: la página trae la cantidad de libros consultada solo para sus autores")
    void autores() {
        var servicio = new AutorServicio(autores, libros);
        Autor a = new Autor(1L, "Ana");
        Autor b = new Autor(2L, "Beto");
        when(autores.buscarPagina(eq(""), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(a, b), i.getArgument(1), 2));
        List<Object[]> filas = new ArrayList<>();
        filas.add(new Object[] {2L, 4L});
        when(autores.librosPorAutor(List.of(1L, 2L))).thenReturn(filas);

        Pagina<Autor> p = servicio.buscar("", 0, 10);

        assertEquals(0L, p.contenido().get(0).getCantidadLibros());
        assertEquals(4L, p.contenido().get(1).getCantidadLibros());
        verify(autores, never()).librosPorAutor();
    }

    @Test
    @DisplayName("Autores: una página vacía no consulta cantidades")
    void autoresSinResultados() {
        var servicio = new AutorServicio(autores, libros);
        when(autores.buscarPagina(eq("%zz%"), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(), i.getArgument(1), 0));
        assertEquals(0, servicio.buscar("zz", 0, 10).total());
        verify(autores, never()).librosPorAutor(anyCollection());
    }

    @Test
    @DisplayName("Reservas: el filtro de estado se traduce a la lista de estados")
    void estadosDeReserva() {
        assertEquals(Reserva.ACTIVAS, ReservaServicio.estadosDe(null));
        assertEquals(Reserva.ACTIVAS, ReservaServicio.estadosDe("ACTIVAS"));
        assertEquals(Reserva.ACTIVAS, ReservaServicio.estadosDe("cualquiera"));
        assertEquals(EnumSet.allOf(Reserva.Estado.class), ReservaServicio.estadosDe("todas"));
        assertEquals(EnumSet.of(Reserva.Estado.EXPIRADA), ReservaServicio.estadosDe(" expirada "));
    }

    @Test
    @DisplayName("Reservas: la página se ordena como la cola y trae el puesto de las pendientes")
    void reservas() {
        var servicio = new ReservaServicio(reservas, libros, lectores, prestamos,
                new ValidadorLector(prestamos, lectores, reglas), reglas);
        Reserva r = Datos.reserva(5, Datos.lector(1), Datos.libro(10, 1, 0), Reserva.Estado.PENDIENTE);
        when(reservas.buscar(eq("%00000001%"), eq(EnumSet.of(Reserva.Estado.PENDIENTE)), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(r), i.getArgument(2), 1));
        when(reservas.countByLibroIdAndEstadoAndFechaReservaBefore(eq(10L), eq(Reserva.Estado.PENDIENTE), any()))
                .thenReturn(2L);

        Pagina<Reserva> p = servicio.buscar("00000001", "PENDIENTE", 0, 10);

        assertEquals(3, p.contenido().get(0).getPosicion());
        var pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(reservas).buscar(any(), any(), pedido.capture());
        assertEquals(Sort.by("fechaReserva", "id"), pedido.getValue().getSort());
        verify(reservas).findByEstadoAndFechaLimiteBefore(eq(Reserva.Estado.DISPONIBLE), any());
    }

    @Test
    @DisplayName("Historial del lector: solo devueltos, cancelados y expirados, del más reciente al más antiguo")
    void historialDelLector() {
        var servicio = new PrestamoServicio(prestamos, libros, lectores, mock(ReservaServicio.class),
                new ValidadorLector(prestamos, lectores, reglas), reglas);
        when(prestamos.historialDeLector(eq(1L), any(), eq(""), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(), i.getArgument(3), 0));

        servicio.historialDeLector(1L, null, 2, 5);

        var etapas = ArgumentCaptor.forClass(java.util.Collection.class);
        var pedido = ArgumentCaptor.forClass(Pageable.class);
        verify(prestamos).historialDeLector(eq(1L), etapas.capture(), eq(""), pedido.capture());
        assertEquals(EnumSet.of(Prestamo.Etapa.DEVUELTO, Prestamo.Etapa.CANCELADO, Prestamo.Etapa.EXPIRADO),
                etapas.getValue());
        assertEquals(PageRequest.of(2, 5, Sort.by(Sort.Direction.DESC, "id")), pedido.getValue());
    }

    @Test
    @DisplayName("Reporte de vencidos: paginado, con días de retraso y multa estimada")
    void vencidos() {
        var servicio = new ReporteServicio(prestamos, lectores, reservas, libroServicio, libros, reglas);
        Lector lector = Datos.lector(1);
        Libro libro = Datos.libro(10, 1, 0);
        LocalDate hoy = LocalDate.now();
        Prestamo atrasado = Datos.prestamo(7, lector, libro, hoy.minusDays(20), hoy.minusDays(4));
        when(prestamos.vencidos(eq("%ana%"), eq(hoy), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(atrasado), i.getArgument(2), 11));

        var p = servicio.vencidos("Ana", 1, 10);

        var fila = p.contenido().get(0);
        assertEquals(7L, fila.prestamoId());
        assertEquals("Ana Pérez", fila.lector());
        assertEquals(4, fila.diasRetraso());
        assertEquals(0, new BigDecimal("4.00").compareTo(fila.multaEstimada()));
        assertEquals(1, p.pagina());
        assertEquals(2, p.totalPaginas());
    }

    @Test
    @DisplayName("Reporte de deudores: paginado con la búsqueda indicada")
    void deudores() {
        var servicio = new ReporteServicio(prestamos, lectores, reservas, libroServicio, libros, reglas);
        var deudor = new LectorDeudor(1L, "Ana", "Pérez", "LEC-00000001", null, new BigDecimal("3.00"), 1L);
        when(prestamos.deudores(eq(""), any(Pageable.class)))
                .thenAnswer(i -> new PageImpl<>(List.of(deudor), i.getArgument(1), 1));

        var p = servicio.deudores(" ", 0, 0);

        assertEquals(List.of(deudor), p.contenido());
        assertEquals(1, p.tamano(), "un tamaño 0 se ajusta a 1");
    }
}
