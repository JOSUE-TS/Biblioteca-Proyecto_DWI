package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Perfil;
import com.example.biblioteca.modelo.Lector;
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

    public record DatosPerfil(@NotBlank @Size(max = 80) String nombres,
                              @NotBlank @Size(max = 80) String apellidos,
                              @Size(max = 20) String telefono,
                              String dni) { }

    public record CambioClave(@NotBlank String claveActual,
                              @NotBlank @Size(min = 8, message = "La contraseña debe tener al menos 8 caracteres")
                              String claveNueva) { }

    @GetMapping
    public Perfil ver(Principal principal) { return servicio.perfil(principal.getName()); }

    /** Datos personales del lector enlazado a la cuenta (un administrador sin lector no tiene). */
    @PutMapping
    public Lector actualizar(@Valid @RequestBody DatosPerfil datos, Principal principal) {
        return servicio.actualizarPerfil(principal.getName(), datos.nombres(), datos.apellidos(),
                datos.telefono(), datos.dni());
    }

    @PutMapping("/clave")
    public Map<String, String> cambiarClave(@Valid @RequestBody CambioClave datos, Principal principal) {
        servicio.cambiarClave(principal.getName(), datos.claveActual(), datos.claveNueva());
        return Map.of("mensaje", "Contraseña actualizada.");
    }
}
