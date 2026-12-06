package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Objetos de prueba reutilizables. */
final class Datos {
    private Datos() { }

    static ReglasPrestamo reglas() {
        // 3 préstamos activos, 14 días de plazo, S/ 1.00 por día, 3 días de retención, 3 reservas.
        return new ReglasPrestamo(3, 14, new BigDecimal("1.00"), 3, 3);
    }

    static Usuario lector(long id) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombre("Ana");
        u.setApellido("Pérez");
        u.setCodigo("LEC-" + id);
        u.setDni(String.format("%08d", id));
        u.setEmail("lector" + id + "@correo.com");
        u.setClave("$2a$10$hash");
        u.setRol(Usuario.Rol.LECTOR);
        return u;
    }

    static Usuario admin(long id) {
        Usuario u = lector(id);
        u.setEmail("admin" + id + "@biblioteca.local");
        u.setRol(Usuario.Rol.ADMIN);
        return u;
    }

    static Libro libro(long id, int totales, int disponibles) {
        Libro l = new Libro();
        l.setId(id);
        l.setTitulo("Cien años de soledad");
        l.setAutor("Gabriel García Márquez");
        l.setEjemplaresTotales(totales);
        l.setEjemplaresDisponibles(disponibles);
        l.setDisponible(disponibles > 0);
        return l;
    }

    static Prestamo prestamo(long id, Usuario u, Libro l, LocalDate inicio, LocalDate estimada) {
        Prestamo p = new Prestamo();
        p.setId(id);
        p.setUsuario(u);
        p.setLibro(l);
        p.setFechaPrestamo(inicio);
        p.setFechaEstimada(estimada);
        return p;
    }

    static Reserva reserva(long id, Usuario u, Libro l, Reserva.Estado estado) {
        Reserva r = new Reserva();
        r.setId(id);
        r.setUsuario(u);
        r.setLibro(l);
        r.setEstado(estado);
        r.setFechaReserva(LocalDateTime.now().minusHours(id));
        return r;
    }
}
