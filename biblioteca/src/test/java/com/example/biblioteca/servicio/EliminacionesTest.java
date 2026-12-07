package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Categoria;
import com.example.biblioteca.repositorio.AutorRepositorio;
import com.example.biblioteca.repositorio.CategoriaRepositorio;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class EliminacionesTest {
    @Mock LibroRepositorio libros;
    @Mock CategoriaRepositorio categorias;
    @Mock PrestamoRepositorio prestamos;
    @Mock ReservaRepositorio reservas;
    @Mock ReservaServicio reservaServicio;
    @Mock PortadaRepositorio portadas;
    @Mock AutorRepositorio autores;

    @Test
    @DisplayName("Un libro con préstamos en el historial no se elimina y el mensaje lo explica")
    void libroConHistorial() {
        var servicio = new LibroServicio(libros, categorias, prestamos, reservas, reservaServicio, portadas, autores);
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 1, 1)));
        when(prestamos.countByLibroId(10L)).thenReturn(1L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(10L));
        assertTrue(ex.getReason().contains("1 préstamo registrado"));
        verify(libros, never()).delete(any());
        verify(portadas, never()).eliminarPorLibro(any());
    }

    @Test
    @DisplayName("Al eliminar un libro se elimina también su portada, antes que el libro")
    void libroSeEliminaConSuPortada() {
        var servicio = new LibroServicio(libros, categorias, prestamos, reservas, reservaServicio, portadas, autores);
        var libro = Datos.libro(10, 1, 1);
        when(libros.findById(10L)).thenReturn(Optional.of(libro));
        servicio.eliminar(10L);
        var orden = inOrder(portadas, libros);
        orden.verify(portadas).eliminarPorLibro(10L);
        orden.verify(libros).delete(libro);
    }

    @Test
    @DisplayName("Una categoría con libros no se elimina")
    void categoriaConLibros() {
        var servicio = new CategoriaServicio(categorias, libros);
        Categoria c = new Categoria();
        c.setId(4L);
        c.setNombre("Novela");
        when(categorias.findById(4L)).thenReturn(Optional.of(c));
        when(libros.countByCategoriaId(4L)).thenReturn(5L);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.eliminar(4L));
        assertTrue(ex.getReason().contains("5 libros asignados"));
        verify(categorias, never()).delete(any());
    }

    @Test
    @DisplayName("No se puede reducir el inventario por debajo de los ejemplares ocupados")
    void inventarioMinimo() {
        var servicio = new LibroServicio(libros, categorias, prestamos, reservas, reservaServicio, portadas, autores);
        when(libros.findById(10L)).thenReturn(Optional.of(Datos.libro(10, 3, 0)));
        when(autores.findAllById(anyList())).thenReturn(List.of(Datos.autor(1, "Gabriel García Márquez")));
        var cambios = Datos.libro(10, 2, 0);
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.actualizar(10L, cambios));
        assertTrue(ex.getReason().contains("3 ejemplares prestados"));
    }
}
