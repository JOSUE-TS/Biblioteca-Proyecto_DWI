package com.example.biblioteca.seguridad;

import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableWebSecurity
public class SeguridadConfiguracion {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UsuarioDetallesServicio detallesServicio,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider proveedor = new DaoAuthenticationProvider(detallesServicio);
        proveedor.setPasswordEncoder(passwordEncoder);
        return new ProviderManager(proveedor);
    }

    /**
     * CORS para cuando el frontend se sirve desde otro origen (en desarrollo se usa el proxy de Angular
     * y no hace falta). Los orígenes vienen de biblioteca.cors.origenes, separados por coma.
     * No se usan cookies (el token va en el header Authorization), así que no se permiten credenciales.
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${biblioteca.cors.origenes}") String origenes) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(origenes.split(","))
                .map(String::trim)
                .filter(o -> !o.isEmpty())
                .toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/**", config);
        return fuente;
    }

    @Bean
    public SecurityFilterChain filtro(HttpSecurity http,
                                     JwtServicio jwt,
                                     UsuarioDetallesServicio detallesServicio,
                                     AuthenticationManager authenticationManager,
                                     CorsConfigurationSource corsConfigurationSource) throws Exception {
        return http
                // Va antes de la autorización: responde los preflight OPTIONS sin pedir token.
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .csrf(csrf -> csrf.disable())
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationManager(authenticationManager)
                .authorizeHttpRequests(auth -> auth
                        // /error debe ser público para que un 403 no se convierta en 401 (cierre de sesión en el frontend).
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.POST, "/auth/login", "/auth/registro").permitAll()
                        // Imagen de portada: pública para que <img src> funcione sin token. Solo GET.
                        .requestMatchers(HttpMethod.GET, "/libros/*/portada").permitAll()
                        .requestMatchers(HttpMethod.GET, "/libros", "/libros/**", "/categorias", "/categorias/**",
                                "/autores", "/autores/**")
                        .hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers(HttpMethod.GET, "/prestamos/mios", "/prestamos/mios/historial", "/prestamos/reglas")
                        .hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers(HttpMethod.POST, "/prestamos/solicitar").hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers(HttpMethod.PUT, "/prestamos/*/renovar").hasAnyRole("ADMIN", "LECTOR")
                        // El lector puede anular su solicitud mientras esté por recoger (el servicio valida que sea suya).
                        .requestMatchers(HttpMethod.PUT, "/prestamos/*/cancelar").hasAnyRole("ADMIN", "LECTOR")
                        // Reservas: cada lector gestiona las suyas; el listado general es del administrador.
                        .requestMatchers(HttpMethod.GET, "/reservas/mias").hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers(HttpMethod.POST, "/reservas").hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers(HttpMethod.PUT, "/reservas/*/cancelar").hasAnyRole("ADMIN", "LECTOR")
                        // Perfil propio: ver datos, editar nombre y cambiar contraseña.
                        .requestMatchers("/perfil", "/perfil/**").hasAnyRole("ADMIN", "LECTOR")
                        .requestMatchers("/libros", "/libros/**", "/categorias", "/categorias/**",
                                "/autores", "/autores/**", "/lectores", "/lectores/**",
                                "/usuarios", "/usuarios/**", "/prestamos", "/prestamos/**",
                                "/reservas", "/reservas/**", "/reportes", "/reportes/**")
                        .hasRole("ADMIN")
                        .anyRequest().authenticated())
                .exceptionHandling(errores -> errores
                        .authenticationEntryPoint((req, res, ex) -> res.sendError(401, "No autorizado"))
                        .accessDeniedHandler((req, res, ex) -> res.sendError(403, "Sin permiso")))
                .addFilterBefore(new JwtFiltro(jwt, detallesServicio),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
