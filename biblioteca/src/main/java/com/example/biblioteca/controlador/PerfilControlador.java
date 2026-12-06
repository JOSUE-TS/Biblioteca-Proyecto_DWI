package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Perfil;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.servicio.UsuarioServicio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

/** Datos de la cuenta que inició sesión (lector o administrador). */
@RestController
@RequestMapping("/perfil")
public class PerfilControlador {
    private final UsuarioServicio servicio;

    public PerfilControlador(UsuarioServicio servicio) { this.servicio = servicio; }

    public record DatosPerfil(@NotBlank @Size(max = 80) String nombre,
                              @NotBlank @Size(max = 80) String apellido,
                              String dni) { }

    public record CambioClave(@NotBlank String claveActual,
                              @NotBlank @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres")
                              String claveNueva) { }

    @GetMapping
    public Perfil ver(Principal principal) { return servicio.perfil(principal.getName()); }

    @PutMapping
    public Usuario actualizar(@Valid @RequestBody DatosPerfil datos, Principal principal) {
        return servicio.actualizarPerfil(principal.getName(), datos.nombre(), datos.apellido(), datos.dni());
    }

    @PutMapping("/clave")
    public Map<String, String> cambiarClave(@Valid @RequestBody CambioClave datos, Principal principal) {
        servicio.cambiarClave(principal.getName(), datos.claveActual(), datos.claveNueva());
        return Map.of("mensaje", "Contraseña actualizada.");
    }
}
