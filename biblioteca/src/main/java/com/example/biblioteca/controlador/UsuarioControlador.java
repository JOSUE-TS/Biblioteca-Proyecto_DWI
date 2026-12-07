package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.DatosCuenta;
import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.servicio.UsuarioServicio;
import jakarta.validation.Valid;
import java.security.Principal;
import java.util.List;
import org.springframework.web.bind.annotation.*;

/** Cuentas de acceso (correo, contraseña y rol). Los lectores se gestionan en /lectores. */
@RestController
@RequestMapping("/usuarios")
public class UsuarioControlador {
    private final UsuarioServicio servicio;
    public UsuarioControlador(UsuarioServicio servicio) { this.servicio = servicio; }

    @GetMapping
    public List<Usuario> listar() { return servicio.listar(); }
    @GetMapping("/pagina")
    public Pagina<Usuario> pagina(@RequestParam(defaultValue = "") String q,
                                  @RequestParam(defaultValue = "0") int pagina,
                                  @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, pagina, tamano);
    }

    @GetMapping("/{id}")
    public Usuario obtener(@PathVariable Long id) { return servicio.obtener(id); }
    @PostMapping
    public Usuario crear(@Valid @RequestBody DatosCuenta dato) { return servicio.crear(dato); }
    @PutMapping("/{id}")
    public Usuario actualizar(@PathVariable Long id, @Valid @RequestBody DatosCuenta dato, Principal principal) {
        return servicio.actualizar(id, dato, principal.getName());
    }
    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id, Principal principal) {
        servicio.eliminar(id, principal.getName());
    }
}
