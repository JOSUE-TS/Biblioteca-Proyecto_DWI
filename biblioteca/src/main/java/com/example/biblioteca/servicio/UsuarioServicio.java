package com.example.biblioteca.servicio;

import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import com.example.biblioteca.repositorio.PrestamoRepositorio;
import com.example.biblioteca.repositorio.ReservaRepositorio;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class UsuarioServicio {
    private final UsuarioRepositorio usuarios;
    private final PasswordEncoder claves;
    private final PrestamoRepositorio prestamos;
    private final ReservaRepositorio reservas;

    public UsuarioServicio(UsuarioRepositorio usuarios, PasswordEncoder claves,
                           PrestamoRepositorio prestamos, ReservaRepositorio reservas) {
        this.usuarios = usuarios;
        this.claves = claves;
        this.prestamos = prestamos;
        this.reservas = reservas;
    }

    public List<Usuario> listar() { return usuarios.findAll(); }

    public Usuario obtener(Long id) {
        return usuarios.findById(id).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
    }

    public Usuario crear(Usuario dato) {
        if (dato.getClave() == null || dato.getClave().length() < 8) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "La clave debe tener al menos 8 caracteres");
        }
        dato.setId(null);
        if (dato.getCodigo() == null || dato.getCodigo().isBlank()) {
            dato.setCodigo(generarCodigoLector());
        }
        dato.setClave(claves.encode(dato.getClave()));
        if (dato.getRol() == null) dato.setRol(Usuario.Rol.LECTOR);
        return usuarios.save(dato);
    }

    private String generarCodigoLector() {
        String codigo;
        do {
            codigo = "LEC-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        } while (usuarios.existsByCodigo(codigo));
        return codigo;
    }

    public Usuario actualizar(Long id, Usuario dato) {
        Usuario actual = obtener(id);
        actual.setNombre(dato.getNombre());
        actual.setApellido(dato.getApellido());
        actual.setCodigo(dato.getCodigo());
        actual.setEmail(dato.getEmail());
        if (dato.getRol() != null) actual.setRol(dato.getRol());
        if (dato.getClave() != null && !dato.getClave().isBlank()) {
            actual.setClave(claves.encode(dato.getClave()));
        }
        return usuarios.save(actual);
    }

    public void eliminar(Long id) {
        Usuario usuario = obtener(id);
        if (usuario.getRol() == Usuario.Rol.ADMIN) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar a un administrador");
        }
        if (prestamos.existsByUsuario_IdAndFechaDevolucionIsNull(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar al usuario porque tiene préstamos pendientes de devolución");
        }
        if (prestamos.existsByUsuario_Id(id) || reservas.existsByUsuario_Id(id)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "No se puede eliminar al usuario porque conserva préstamos o reservas asociados");
        }
        usuarios.delete(usuario);
    }
}
