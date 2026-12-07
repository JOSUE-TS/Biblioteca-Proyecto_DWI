package com.example.biblioteca.seguridad;

import com.example.biblioteca.modelo.Usuario;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class DatosIniciales {
    private static final Logger log = LoggerFactory.getLogger(DatosIniciales.class);
    private static final String CLAVE_ADMIN_DEMO = "Admin12345";
    private static final String SECRETO_JWT_DEMO = "biblioteca-proyecto-clave-de-pruebas-cambiar-antes-de-publicar-2026";

    /** Después de MigracionDatos (HIGHEST_PRECEDENCE), que ajusta la tabla usuario de bases antiguas. */
    @Bean
    @Order(Ordered.LOWEST_PRECEDENCE)
    CommandLineRunner crearAdministrador(UsuarioRepositorio usuarios, PasswordEncoder encoder,
                  @Value("${biblioteca.admin.email}") String email,
                  @Value("${biblioteca.admin.clave}") String clave,
                  @Value("${jwt.secreto}") String secretoJwt) {
        return args -> {
            if (CLAVE_ADMIN_DEMO.equals(clave)) {
                log.warn("Se usa la clave de administrador de demostración. "
                        + "Define la variable de entorno ADMIN_CLAVE antes de publicar la aplicación.");
            }
            if (SECRETO_JWT_DEMO.equals(secretoJwt)) {
                log.warn("Se usa el secreto JWT de demostración. "
                        + "Define la variable de entorno JWT_SECRETO (mínimo 32 caracteres) antes de publicar.");
            }
            if (usuarios.findByEmail(email).isEmpty()) {
                Usuario admin = new Usuario();
                admin.setEmail(email);
                admin.setClave(encoder.encode(clave));
                admin.setRol(Usuario.Rol.ADMIN);
                usuarios.save(admin);
            }
        };
    }
}
