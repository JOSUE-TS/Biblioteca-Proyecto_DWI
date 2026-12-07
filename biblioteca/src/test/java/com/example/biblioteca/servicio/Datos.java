package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Autor;
import com.example.biblioteca.modelo.Lector;
import com.example.biblioteca.modelo.Libro;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.modelo.Usuario;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;

/** Objetos de prueba reutilizables. */
final class Datos {
    private Datos() { }

    static ReglasPrestamo reglas() {
        // 3 préstamos, 14 días de plazo, S/ 1.00 por día, 3 días de retención, 3 reservas, 2 días para recoger.
        return new ReglasPrestamo(3, 14, new BigDecimal("1.00"), 3, 3);
    }

    static Lector lector(long id) {
        Lector l = new Lector();
        l.setId(id);
        l.setNombres("Ana");
        l.setApellidos("Pérez");
        l.setCodigo("LEC-" + String.format("%08d", id));
        l.setDni(String.format("%08d", id));
        l.setCorreo("lector" + id + "@correo.com");
        l.setEstado(Lector.Estado.ACTIVO);
        return l;
    }

    /** Cuenta LECTOR enlazada al lector indicado. */
    static Usuario cuenta(long id, Lector lector) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail("lector" + id + "@correo.com");
        u.setClave("$2a$10$hash");
        u.setRol(Usuario.Rol.LECTOR);
        u.setLector(lector);
        return u;
    }

    static Usuario admin(long id) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setEmail("admin" + id + "@biblioteca.local");
        u.setClave("$2a$10$hash");
        u.setRol(Usuario.Rol.ADMIN);
        return u;
    }

    static Autor autor(long id, String nombre) {
        return new Autor(id, nombre);
    }

    static Libro libro(long id, int totales, int disponibles) {
        Libro l = new Libro();
        l.setId(id);
        l.setTitulo("Cien años de soledad");
        l.setAutores(new LinkedHashSet<>(List.of(autor(1, "Gabriel García Márquez"))));
        l.setEjemplaresTotales(totales);
        l.setEjemplaresDisponibles(disponibles);
        l.setDisponible(disponibles > 0);
        return l;
    }

    /** Préstamo entregado (ACTIVO) en la fecha inicio. */
    static Prestamo prestamo(long id, Lector lector, Libro l, LocalDate inicio, LocalDate estimada) {
        Prestamo p = new Prestamo();
        p.setId(id);
        p.setLector(lector);
        p.setLibro(l);
        p.setEtapa(Prestamo.Etapa.ACTIVO);
        p.setFechaPrestamo(inicio);
        p.setFechaEstimada(estimada);
        return p;
    }

    /** Solicitud web POR_RECOGER hecha hoy, con días de préstamo y límite para recoger. */
    static Prestamo solicitud(long id, Lector lector, Libro l, int dias, LocalDate limiteRecojo) {
        Prestamo p = new Prestamo();
        p.setId(id);
        p.setLector(lector);
        p.setLibro(l);
        p.setEtapa(Prestamo.Etapa.POR_RECOGER);
        p.setFechaSolicitud(LocalDate.now());
        p.setDiasPrestamo(dias);
        p.setFechaLimiteRecojo(limiteRecojo);
        return p;
    }

    static Reserva reserva(long id, Lector lector, Libro l, Reserva.Estado estado) {
        Reserva r = new Reserva();
        r.setId(id);
        r.setLector(lector);
        r.setLibro(l);
        r.setEstado(estado);
        r.setFechaReserva(LocalDateTime.now().minusHours(id));
        return r;
    }
}
