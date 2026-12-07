package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.PorEntregar;
import com.example.biblioteca.dto.ReglasDto;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.servicio.PrestamoServicio;
import com.example.biblioteca.servicio.ReglasPrestamo;
import com.example.biblioteca.servicio.UsuarioServicio;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/prestamos")
public class PrestamoControlador {
    private final PrestamoServicio servicio;
    private final UsuarioServicio usuarios;
    private final ReglasPrestamo reglas;

    public PrestamoControlador(PrestamoServicio servicio, UsuarioServicio usuarios, ReglasPrestamo reglas) {
        this.servicio = servicio;
        this.usuarios = usuarios;
        this.reglas = reglas;
    }

    /** Préstamo registrado en mostrador: el libro se entrega en el momento. */
    public record NuevoPrestamo(@NotNull Long libroId, @NotNull Long lectorId,
                                @NotNull LocalDate fechaEstimada, String observacion) { }
    /** fechaEstimada es opcional: en solicitudes por recoger solo se cambia la observación. */
    public record CambioPrestamo(LocalDate fechaEstimada, String observacion) { }
    /** Cuerpo opcional de la renovación: si no se envía fecha, se extiende el plazo máximo desde hoy. */
    public record Renovacion(LocalDate fechaEstimada) { }
    /** Solicitud web: el lector elige cuántos días quiere el libro; se cuentan desde que lo recoge. */
    public record SolicitudPrestamo(@NotNull Long libroId, @NotNull Integer diasPrestamo,
                                    String observacion) { }

    /** Reglas vigentes (límite, plazo, multa, días para recoger). Disponible para lectores y administradores. */
    @GetMapping("/reglas")
    public ReglasDto reglas() {
        return new ReglasDto(reglas.getMaxPrestamosActivos(), reglas.getPlazoMaximoDias(),
                reglas.getMultaPorDia(), reglas.getDiasRetencionReserva(), reglas.getMaxReservasActivas(),
                reglas.getMaxRenovaciones(), reglas.getDiasAviso(), reglas.getDiasRecojo());
    }

    @GetMapping("/mios")
    public List<Prestamo> misPrestamos(Principal principal) {
        return servicio.listarPorLector(usuarios.lectorIdDe(principal.getName()));
    }

    /** Historial paginado del lector (devueltos, cancelados y expirados), con búsqueda por título. */
    @GetMapping("/mios/historial")
    public Pagina<Prestamo> miHistorial(@RequestParam(defaultValue = "") String q,
                                        @RequestParam(defaultValue = "0") int pagina,
                                        @RequestParam(defaultValue = "10") int tamano,
                                        Principal principal) {
        return servicio.historialDeLector(usuarios.lectorIdDe(principal.getName()), q, pagina, tamano);
    }

    /** El lector pide el libro: queda POR_RECOGER y tiene unos días para retirarlo en mostrador. */
    @PostMapping("/solicitar")
    public Prestamo solicitar(@Valid @RequestBody SolicitudPrestamo dato, Principal principal) {
        return servicio.solicitar(dato.libroId(), usuarios.lectorIdDe(principal.getName()),
                dato.diasPrestamo(), dato.observacion());
    }

    /** Anula una solicitud por recoger. El lector solo las suyas; el administrador, cualquiera. */
    @PutMapping("/{id}/cancelar")
    public Prestamo cancelar(@PathVariable Long id, Authentication auth) {
        return servicio.cancelarSolicitud(id, esAdmin(auth) ? null : usuarios.lectorIdDe(auth.getName()));
    }

    @GetMapping
    public List<Prestamo> listar(@RequestParam(required = false) Long lectorId) {
        return lectorId == null ? servicio.listar() : servicio.listarPorLector(lectorId);
    }

    /**
     * Listado paginado con búsqueda (libro, autor o lector), filtro de estado y, opcionales,
     * lectorId (historial de un lector), anio y mes del préstamo.
     */
    @GetMapping("/pagina")
    public Pagina<Prestamo> pagina(@RequestParam(defaultValue = "") String q,
                                   @RequestParam(defaultValue = "TODOS") String estado,
                                   @RequestParam(required = false) Long lectorId,
                                   @RequestParam(required = false) Integer anio,
                                   @RequestParam(required = false) Integer mes,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, estado, lectorId, anio, mes, pagina, tamano);
    }

    /** Pestaña "Por entregar": solicitudes web y reservas apartadas; con dni, solo las de ese lector. */
    @GetMapping("/por-entregar")
    public PorEntregar porEntregar(@RequestParam(defaultValue = "") String dni) {
        return servicio.porEntregar(dni);
    }

    @GetMapping("/{id}")
    public Prestamo obtener(@PathVariable Long id) { return servicio.obtener(id); }

    @PostMapping
    public Prestamo crear(@Valid @RequestBody NuevoPrestamo dato) {
        return servicio.crear(dato.libroId(), dato.lectorId(), dato.fechaEstimada(), dato.observacion());
    }

    /** Entrega en mostrador de una solicitud web: el préstamo empieza hoy. */
    @PutMapping("/{id}/entregar")
    public Prestamo entregar(@PathVariable Long id) { return servicio.entregar(id); }

    @PutMapping("/{id}")
    public Prestamo actualizar(@PathVariable Long id, @Valid @RequestBody CambioPrestamo dato) {
        return servicio.actualizar(id, dato.fechaEstimada(), dato.observacion());
    }

    /**
     * Renueva un préstamo. El lector solo puede renovar los suyos; el administrador, cualquiera.
     * Las reglas (máximo de renovaciones, vencido, reservas de otros, plazo) las aplica el servicio.
     */
    @PutMapping("/{id}/renovar")
    public Prestamo renovar(@PathVariable Long id, @RequestBody(required = false) Renovacion dato,
                            Authentication auth) {
        return servicio.renovar(id, dato == null ? null : dato.fechaEstimada(),
                esAdmin(auth) ? null : usuarios.lectorIdDe(auth.getName()));
    }

    @PutMapping("/{id}/devolver")
    public Prestamo devolver(@PathVariable Long id) { return servicio.devolver(id); }

    @PutMapping("/{id}/pagar-multa")
    public Prestamo pagarMulta(@PathVariable Long id) { return servicio.pagarMulta(id); }

    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id) { servicio.eliminar(id); }

    private static boolean esAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
