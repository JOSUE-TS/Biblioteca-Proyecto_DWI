package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.servicio.PrestamoServicio;
import com.example.biblioteca.servicio.ReservaServicio;
import com.example.biblioteca.servicio.UsuarioServicio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/reservas")
public class ReservaControlador {
    private final ReservaServicio servicio;
    private final PrestamoServicio prestamos;
    private final UsuarioServicio usuarios;

    public ReservaControlador(ReservaServicio servicio, PrestamoServicio prestamos, UsuarioServicio usuarios) {
        this.servicio = servicio;
        this.prestamos = prestamos;
        this.usuarios = usuarios;
    }

    public record NuevaReserva(@NotNull Long libroId) { }
    /** Días de préstamo que se dan al entregar el ejemplar apartado. */
    public record EntregaReserva(@NotNull Integer diasPrestamo, String observacion) { }

    /** Reservas activas de toda la biblioteca (solo administrador). */
    @GetMapping
    public List<Reserva> listar() { return servicio.listarActivas(); }

    /**
     * Listado paginado del administrador. estado: ACTIVAS (por defecto), TODAS, PENDIENTE,
     * DISPONIBLE, COMPLETADA, CANCELADA o EXPIRADA.
     */
    @GetMapping("/pagina")
    public Pagina<Reserva> pagina(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(defaultValue = "ACTIVAS") String estado,
                                  @RequestParam(defaultValue = "0") int pagina,
                                  @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, estado, pagina, tamano);
    }

    @GetMapping("/mias")
    public List<Reserva> mias(Authentication auth) {
        return servicio.listarPorLector(usuarios.lectorIdDe(auth.getName()));
    }

    @PostMapping
    public Reserva reservar(@Valid @RequestBody NuevaReserva dato, Authentication auth) {
        return servicio.reservar(dato.libroId(), usuarios.lectorIdDe(auth.getName()));
    }

    /** El lector cancela las suyas; el administrador puede cancelar cualquiera. */
    @PutMapping("/{id}/cancelar")
    public Reserva cancelar(@PathVariable Long id, Authentication auth) {
        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return servicio.cancelar(id, esAdmin ? null : usuarios.lectorIdDe(auth.getName()));
    }

    /** Mostrador (solo ADMIN): entrega el ejemplar apartado y empieza el préstamo hoy. */
    @PutMapping("/{id}/entregar")
    public Prestamo entregar(@PathVariable Long id, @Valid @RequestBody EntregaReserva dato) {
        return prestamos.entregarReserva(id, dato.diasPrestamo(), dato.observacion());
    }
}
