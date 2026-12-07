package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import com.example.biblioteca.modelo.Autor;
import java.time.Year;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

/** Ejemplares coherentes al editar un libro y validación de ISBN y año. */
@ExtendWith(MockitoExtension.class)
@SuppressWarnings("unchecked")
class LibroServicioTest {
    @Mock LibroRepositorio libros;
    @Mock CategoriaRepositorio categorias;
    @Mock PrestamoRepositorio prestamos;
    @Mock ReservaRepositorio reservas;
    @Mock ReservaServicio reservaServicio;
    @Mock PortadaRepositorio portadas;
    @Mock AutorRepositorio autores;

    LibroServicio servicio;

    @BeforeEach
    void preparar() {
        servicio = new LibroServicio(libros, categorias, prestamos, reservas, reservaServicio, portadas, autores);
        lenient().when(libros.save(any(Libro.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(autores.findAllById(anyList())).thenAnswer(i -> ((List<Long>) i.getArgument(0)).stream()
                .map(id -> Datos.autor(id, "Autor " + id)).toList());
    }

    private void ocupados(long prestados, long apartados) {
        when(prestamos.countByLibroIdAndEtapaIn(eq(10L), anyCollection())).thenReturn(prestados);
        when(reservas.countByLibroIdAndEstadoIn(eq(10L), anyCollection())).thenReturn(apartados);
    }

    private static Libro cambios(int totales) {
        return Datos.libro(10, totales, 0);
    }

    // ---- Ejemplares ----

    @Test
    @DisplayName("Al aumentar el inventario se recalculan disponibles y disponible")
    void aumentarInventario() {
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 2, 0)));
        ocupados(2, 0);
        Libro r = servicio.actualizar(10L, cambios(5));
        assertEquals(5, r.getEjemplaresTotales());
        assertEquals(3, r.getEjemplaresDisponibles());
        assertTrue(r.isDisponible());
        verify(reservaServicio).apartarEjemplaresLibres(r);
    }

    @Test
    @DisplayName("Al reducir hasta los ocupados quedan 0 disponibles y el libro no disponible")
    void reducirHastaOcupados() {
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 5, 3)));
        ocupados(1, 1);
        Libro r = servicio.actualizar(10L, cambios(2));
        assertEquals(0, r.getEjemplaresDisponibles());
        assertFalse(r.isDisponible());
    }

    @Test
    @DisplayName("No se reduce por debajo de prestados + apartados aunque los contadores estén desfasados")
    void reducirPorDebajoDeLoReal() {
        // Los contadores dicen 3 de 3 disponibles, pero en la base hay 2 préstamos y 1 apartado.
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 3, 3)));
        ocupados(2, 1);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.actualizar(10L, cambios(2)));
        assertTrue(ex.getReason().contains("3 ejemplares prestados"));
        verify(libros, never()).save(any());
    }

    @Test
    @DisplayName("Los disponibles nunca quedan por encima del total ni negativos")
    void disponiblesDentroDelRango() {
        // Contador corrupto: 5 disponibles con 3 totales.
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 3, 5)));
        ocupados(0, 0);
        Libro r = servicio.actualizar(10L, cambios(3));
        assertEquals(3, r.getEjemplaresDisponibles());
        assertTrue(r.getEjemplaresDisponibles() >= 0);
    }

    // ---- ISBN ----

    @Test
    @DisplayName("ISBN-10 e ISBN-13 válidos, con o sin guiones")
    void isbnValidos() {
        assertTrue(LibroServicio.isbnValido("0306406152"));
        assertTrue(LibroServicio.isbnValido("0-306-40615-2"));
        assertTrue(LibroServicio.isbnValido("080442957X"));
        assertTrue(LibroServicio.isbnValido("9780306406157"));
        assertTrue(LibroServicio.isbnValido("978-0-306-40615-7"));
        assertTrue(LibroServicio.isbnValido(null));
        assertTrue(LibroServicio.isbnValido(""));
    }

    @Test
    @DisplayName("ISBN con longitud o caracteres incorrectos se rechaza")
    void isbnInvalidos() {
        assertFalse(LibroServicio.isbnValido("12345"));
        assertFalse(LibroServicio.isbnValido("97803064061"));     // 11 dígitos
        assertFalse(LibroServicio.isbnValido("978030640615X"));   // X solo al final de un ISBN-10
        assertFalse(LibroServicio.isbnValido("ISBN 0306406152"));
        assertFalse(LibroServicio.isbnValido("0306/406152"));
    }

    @Test
    @DisplayName("No se crea un libro con ISBN inválido")
    void crearConIsbnInvalido() {
        Libro l = Datos.libro(0, 1, 1);
        l.setIsbn("abc-123");
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(l));
        assertTrue(ex.getReason().contains("ISBN"));
        verify(libros, never()).save(any());
    }

    // ---- Año ----

    @Test
    @DisplayName("Año de publicación entre 1450 y el año actual")
    void anioDePublicacion() {
        int actual = Year.now().getValue();
        Libro antiguo = Datos.libro(0, 1, 1);
        antiguo.setAnioPublicacion(1449);
        assertThrows(ResponseStatusException.class, () -> servicio.crear(antiguo));

        Libro futuro = Datos.libro(0, 1, 1);
        futuro.setAnioPublicacion(actual + 1);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(futuro));
        assertTrue(ex.getReason().contains(String.valueOf(actual)));

        Libro limiteInferior = Datos.libro(0, 1, 1);
        limiteInferior.setAnioPublicacion(1450);
        assertNotNull(servicio.crear(limiteInferior));

        Libro esteAnio = Datos.libro(0, 1, 1);
        esteAnio.setAnioPublicacion(actual);
        assertNotNull(servicio.crear(esteAnio));
    }

    @Test
    @DisplayName("Al editar también se valida el año")
    void editarConAnioInvalido() {
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 1, 1)));
        Libro c = cambios(1);
        c.setAnioPublicacion(Year.now().getValue() + 5);
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(10L, c));
        verify(libros, never()).save(any());
    }
    // ---- Autores ----

    @Test
    @DisplayName("Un libro sin autores no se guarda")
    void libroSinAutores() {
        Libro l = Datos.libro(0, 1, 1);
        l.setAutores(new LinkedHashSet<>());
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(l));
        assertTrue(ex.getReason().contains("al menos un autor"));
        verify(libros, never()).save(any());
    }

    @Test
    @DisplayName("Se guardan varios autores tomados de la base (basta enviar sus id)")
    void variosAutores() {
        Libro l = Datos.libro(0, 1, 1);
        l.setAutores(new LinkedHashSet<>(List.of(new Autor(3L, null), new Autor(4L, null), new Autor(3L, null))));
        Libro r = servicio.crear(l);
        assertEquals(2, r.getAutores().size());
        assertEquals("Autor 3, Autor 4", r.getAutoresTexto());
    }

    @Test
    @DisplayName("Un autor inexistente responde 404")
    void autorInexistente() {
        when(autores.findAllById(anyList())).thenReturn(List.of());
        Libro l = Datos.libro(0, 1, 1);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(l));
        assertEquals(404, ex.getStatusCode().value());
    }

    @Test
    @DisplayName("Al editar se reemplazan los autores del libro")
    void editarAutores() {
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 1, 1)));
        ocupados(0, 0);
        Libro c = cambios(1);
        c.setAutores(new LinkedHashSet<>(List.of(new Autor(7L, null))));
        Libro r = servicio.actualizar(10L, c);
        assertEquals("Autor 7", r.getAutoresTexto());
    }
}
