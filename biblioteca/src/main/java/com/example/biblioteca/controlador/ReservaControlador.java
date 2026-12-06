package com.example.biblioteca.controlador;

import com.example.biblioteca.modelo.Reserva;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import com.example.biblioteca.servicio.ReservaServicio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/reservas")
public class ReservaControlador {
    private final ReservaServicio servicio;
    private final UsuarioRepositorio usuarios;
    public ReservaControlador(ReservaServicio servicio, UsuarioRepositorio usuarios) { this.servicio = servicio; this.usuarios = usuarios; }
    public record NuevaReserva(@NotNull Long libroId, @NotNull java.time.LocalDate fechaPrestamo) { }
    public record CambioEstado(@NotNull Reserva.Estado estado) { }

    @GetMapping("/mias")
    public List<Reserva> mias(Principal principal) {
        var usuario = usuarios.findByEmail(principal.getName()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        return servicio.listarDeUsuario(usuario.getId());
    }
    @PostMapping("/solicitar")
    public Reserva solicitar(@Valid @RequestBody NuevaReserva dato, Principal principal) {
        var usuario = usuarios.findByEmail(principal.getName()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        return servicio.crear(dato.libroId(), usuario.getId(), dato.fechaPrestamo());
    }
    @GetMapping public List<Reserva> listar() { return servicio.listar(); }
    @PostMapping public Reserva crear(@Valid @RequestBody ReservaControlador.NuevaReserva dato, Principal principal) {
        var usuario = usuarios.findByEmail(principal.getName()).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
        return servicio.crear(dato.libroId(), usuario.getId(), dato.fechaPrestamo());
    }
    @PutMapping("/{id}/estado")
    public Reserva cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambioEstado dato) { return servicio.cambiarEstado(id, dato.estado()); }
}
