package com.example.biblioteca.controlador;

import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import com.example.biblioteca.servicio.ReservaServicio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/reservas")
public class ReservaControlador {
    private final ReservaServicio servicio;
    private final UsuarioRepositorio usuarios;

    public ReservaControlador(ReservaServicio servicio, UsuarioRepositorio usuarios) {
        this.servicio = servicio;
        this.usuarios = usuarios;
    }

    public record NuevaReserva(@NotNull Long libroId) { }

    /** Reservas activas de toda la biblioteca (solo administrador). */
    @GetMapping
    public List<Reserva> listar() { return servicio.listarActivas(); }

    @GetMapping("/mias")
    public List<Reserva> mias(Authentication auth) {
        return servicio.listarPorUsuario(idDe(auth));
    }

    @PostMapping
    public Reserva reservar(@Valid @RequestBody NuevaReserva dato, Authentication auth) {
        return servicio.reservar(dato.libroId(), idDe(auth));
    }

    /** El lector cancela las suyas; el administrador puede cancelar cualquiera. */
    @PutMapping("/{id}/cancelar")
    public Reserva cancelar(@PathVariable Long id, Authentication auth) {
        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        return servicio.cancelar(id, esAdmin ? null : idDe(auth));
    }

    private Long idDe(Authentication auth) {
        return usuarios.findByEmail(auth.getName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado")).getId();
    }
}
