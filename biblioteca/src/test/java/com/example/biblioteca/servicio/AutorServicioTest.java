package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import java.util.ArrayList;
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
class AutorServicioTest {
    @Mock AutorRepositorio autores;
    @Mock LibroRepositorio libros;
    AutorServicio servicio;

    @BeforeEach
    void preparar() {
        servicio = new AutorServicio(autores, libros);
        lenient().when(autores.save(any(Autor.class))).thenAnswer(i -> i.getArgument(0));
    }

    @Test
    @DisplayName("Crear normaliza espacios y rechaza nombres vacíos")
    void crear() {
        assertEquals("Isabel Allende", servicio.crear(new Autor(null, "  Isabel   Allende ")).getNombre());
        assertThrows(ResponseStatusException.class, () -> servicio.crear(new Autor(null, "   ")));
    }

    @Test
    @DisplayName("No se repite un autor (sin distinguir mayúsculas)")
    void duplicado() {
        when(autores.findByNombreIgnoreCase("isabel allende")).thenReturn(Optional.of(new Autor(1L, "Isabel Allende")));
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.crear(new Autor(null, "isabel allende")));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());

        when(autores.findById(2L)).thenReturn(Optional.of(new Autor(2L, "Otro")));
        when(autores.existsByNombreIgnoreCaseAndIdNot("Isabel Allende", 2L)).thenReturn(true);
        assertThrows(ResponseStatusException.class, () -> servicio.actualizar(2L, new Autor(null, "Isabel Allende")));
    }

    @Test
    @DisplayName("No se elimina un autor que tiene libros")
    void noEliminarConLibros() {
        Autor autor = new Autor(3L, "Mario Vargas Llosa");
        when(autores.findById(3L)).thenReturn(Optional.of(autor));
        when(libros.countByAutoresId(3L)).thenReturn(2L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(3L));
        assertEquals(HttpStatus.CONFLICT.value(), ex.getStatusCode().value());
        assertTrue(ex.getReason().contains("2 libros"));
        verify(autores, never()).delete(any());
    }

    @Test
    @DisplayName("Un autor sin libros se elimina")
    void eliminarSinLibros() {
        Autor autor = new Autor(4L, "Sin libros");
        when(autores.findById(4L)).thenReturn(Optional.of(autor));
        when(libros.countByAutoresId(4L)).thenReturn(0L);
        servicio.eliminar(4L);
        verify(autores).delete(autor);
    }

    @Test
    @DisplayName("El listado incluye la cantidad de libros de cada autor")
    void listarConCantidad() {
        when(autores.buscar("")).thenReturn(new ArrayList<>(List.of(new Autor(1L, "A"), new Autor(2L, "B"))));
        List<Object[]> filas = new ArrayList<>();
        filas.add(new Object[] {1L, 5L});
        when(autores.librosPorAutor()).thenReturn(filas);
        List<Autor> lista = servicio.listar(null);
        assertEquals(5L, lista.get(0).getCantidadLibros());
        assertEquals(0L, lista.get(1).getCantidadLibros());
    }

    @Test
    @DisplayName("Migración: el texto antiguo se separa por comas sin duplicados")
    void separarNombres() {
        assertEquals(List.of("Abraham Silberschatz", "Henry F. Korth", "S. Sudarshan"),
                AutorServicio.separarNombres("Abraham Silberschatz, Henry F. Korth y S. Sudarshan"));
        assertEquals(List.of("José Ortega y Gasset"), AutorServicio.separarNombres("José Ortega y Gasset"));
        assertEquals(List.of("A", "b"), AutorServicio.separarNombres("A, b ,  B, a,, "));
        assertEquals(List.of("Pressman", "Maxim"), AutorServicio.separarNombres("Pressman, Maxim y otros"));
        assertEquals(List.of(), AutorServicio.separarNombres("  "));
        assertEquals(List.of(), AutorServicio.separarNombres(null));
    }
}
