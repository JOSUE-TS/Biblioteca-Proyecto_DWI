package com.example.biblioteca.servicio;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Portada;
import com.example.biblioteca.repositorio.LibroRepositorio;
import com.example.biblioteca.repositorio.PortadaRepositorio;
import java.util.Arrays;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class PortadaServicioTest {
    /** Cabeceras mínimas que identifican cada formato (el resto del archivo no importa). */
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0d, 0x0a, 0x1a, 0x0a, 1, 2, 3};
    static final byte[] JPG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 1, 2, 3};
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 1, 2};

    @Mock PortadaRepositorio portadas;
    @Mock LibroRepositorio libros;

    PortadaServicio servicio;
    Libro libro;

    @BeforeEach
    void preparar() {
        servicio = new PortadaServicio(portadas, libros);
        libro = Datos.libro(10, 1, 1);
        lenient().when(libros.findById(10L)).thenReturn(Optional.of(libro));
        lenient().when(libros.save(any(Libro.class))).thenAnswer(i -> i.getArgument(0));
        lenient().when(portadas.save(any(Portada.class))).thenAnswer(i -> i.getArgument(0));
    }

    private static MockMultipartFile archivo(byte[] datos, String tipo) {
        return new MockMultipartFile("archivo", "portada", tipo, datos);
    }

    private static HttpStatus estadoDe(ResponseStatusException ex) {
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    @Test
    @DisplayName("Guarda una portada nueva en la base y el libro queda con su URL versionada")
    void guardaPortadaNueva() {
        when(portadas.findByLibroId(10L)).thenReturn(Optional.empty());

        Libro resultado = servicio.guardar(10L, archivo(PNG, "image/png"));

        var captor = ArgumentCaptor.forClass(Portada.class);
        verify(portadas).save(captor.capture());
        Portada guardada = captor.getValue();
        assertSame(libro, guardada.getLibro());
        assertArrayEquals(PNG, guardada.getDatos());
        assertEquals("image/png", guardada.getTipoContenido());
        assertEquals(PNG.length, guardada.getTamano());
        assertNotNull(guardada.getFechaSubida());
        assertTrue(resultado.getPortadaUrl().matches("/libros/10/portada\\?v=\\d+"));
        assertTrue(resultado.tienePortada());
    }

    @Test
    @DisplayName("Reemplaza la portada existente (misma fila) y cambia la versión de la URL")
    void reemplazaPortada() {
        Portada anterior = new Portada();
        anterior.setId(5L);
        anterior.setLibro(libro);
        anterior.setDatos(PNG);
        anterior.setTipoContenido("image/png");
        libro.setPortadaUrl("/libros/10/portada?v=1");
        when(portadas.findByLibroId(10L)).thenReturn(Optional.of(anterior));

        Libro resultado = servicio.guardar(10L, archivo(JPG, "image/jpeg"));

        verify(portadas).save(anterior);
        assertEquals(5L, anterior.getId());
        assertArrayEquals(JPG, anterior.getDatos());
        assertEquals("image/jpeg", anterior.getTipoContenido());
        assertNotEquals("/libros/10/portada?v=1", resultado.getPortadaUrl());
    }

    @Test
    @DisplayName("Acepta WEBP y detecta el tipo por el contenido, no por lo que declara el navegador")
    void detectaTipoPorContenido() {
        when(portadas.findByLibroId(10L)).thenReturn(Optional.empty());
        servicio.guardar(10L, archivo(WEBP, "application/octet-stream"));
        var captor = ArgumentCaptor.forClass(Portada.class);
        verify(portadas).save(captor.capture());
        assertEquals("image/webp", captor.getValue().getTipoContenido());
    }

    @Test
    @DisplayName("Elimina la portada y el libro queda sin URL")
    void eliminaPortada() {
        libro.setPortadaUrl("/libros/10/portada?v=1");

        Libro resultado = servicio.eliminar(10L);

        verify(portadas).eliminarPorLibro(10L);
        assertNull(resultado.getPortadaUrl());
        assertFalse(resultado.tienePortada());
    }

    @Test
    @DisplayName("Rechaza un archivo que no es JPG, PNG ni WEBP aunque diga ser image/png")
    void rechazaTipoInvalido() {
        byte[] gif = "GIF89a-contenido".getBytes();
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.guardar(10L, archivo(gif, "image/png")));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("JPG, PNG o WEBP"));
        verify(portadas, never()).save(any());
        verify(libros, never()).save(any());
    }

    @Test
    @DisplayName("Rechaza una imagen de más de 5 MB")
    void rechazaTamanoInvalido() {
        byte[] grande = Arrays.copyOf(PNG, (int) PortadaServicio.MAX_BYTES + 1);
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.guardar(10L, archivo(grande, "image/png")));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        assertTrue(ex.getReason().contains("5 MB"));
        verify(portadas, never()).save(any());
    }

    @Test
    @DisplayName("Rechaza un archivo vacío")
    void rechazaArchivoVacio() {
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.guardar(10L, archivo(new byte[0], "image/png")));
        assertEquals(HttpStatus.BAD_REQUEST, estadoDe(ex));
        verify(portadas, never()).save(any());
    }

    @Test
    @DisplayName("Si el libro no existe responde 404 y no guarda nada")
    void libroInexistente() {
        when(libros.findById(99L)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class,
                () -> servicio.guardar(99L, archivo(PNG, "image/png")));
        assertEquals(HttpStatus.NOT_FOUND, estadoDe(ex));
        verify(portadas, never()).save(any());
    }

    @Test
    @DisplayName("Pedir la portada de un libro sin portada responde 404")
    void sinPortada() {
        when(portadas.findByLibroId(10L)).thenReturn(Optional.empty());
        var ex = assertThrows(ResponseStatusException.class, () -> servicio.obtener(10L));
        assertEquals(HttpStatus.NOT_FOUND, estadoDe(ex));
    }
}
