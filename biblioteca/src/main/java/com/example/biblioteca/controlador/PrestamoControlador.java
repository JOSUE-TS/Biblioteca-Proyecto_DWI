package com.example.biblioteca.controlador;

import com.example.biblioteca.dto.Pagina;
import com.example.biblioteca.dto.ReglasDto;
import com.example.biblioteca.modelo.Prestamo;
import com.example.biblioteca.repositorio.UsuarioRepositorio;
import com.example.biblioteca.servicio.PrestamoServicio;
import com.example.biblioteca.servicio.ReglasPrestamo;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.security.Principal;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/prestamos")
public class PrestamoControlador {
    private final PrestamoServicio servicio;
    private final UsuarioRepositorio usuarios;
    private final ReglasPrestamo reglas;

    public PrestamoControlador(PrestamoServicio servicio, UsuarioRepositorio usuarios, ReglasPrestamo reglas) {
        this.servicio = servicio;
        this.usuarios = usuarios;
        this.reglas = reglas;
    }

    public record NuevoPrestamo(@NotNull Long libroId, @NotNull Long usuarioId,
                                @NotNull LocalDate fechaEstimada, String observacion) { }
    public record CambioPrestamo(@NotNull LocalDate fechaEstimada, String observacion) { }
    public record SolicitudPrestamo(@NotNull Long libroId, @NotNull LocalDate fechaEstimada,
                                    String observacion) { }

    /** Reglas vigentes (límite, plazo, multa). Disponible para lectores y administradores. */
    @GetMapping("/reglas")
    public ReglasDto reglas() {
        return new ReglasDto(reglas.getMaxPrestamosActivos(), reglas.getPlazoMaximoDias(),
                reglas.getMultaPorDia(), reglas.getDiasRetencionReserva(), reglas.getMaxReservasActivas());
    }

    @GetMapping("/mios")
    public List<Prestamo> misPrestamos(Principal principal) {
        return servicio.listarPorUsuario(idDe(principal));
    }

    @PostMapping("/solicitar")
    public Prestamo solicitar(@Valid @RequestBody SolicitudPrestamo dato, Principal principal) {
        return servicio.crear(dato.libroId(), idDe(principal), dato.fechaEstimada(), dato.observacion());
    }

    @GetMapping
    public List<Prestamo> listar(@RequestParam(required = false) Long usuarioId) {
        return usuarioId == null ? servicio.listar() : servicio.listarPorUsuario(usuarioId);
    }

    /** Listado paginado con búsqueda (libro o lector) y filtro de estado. */
    @GetMapping("/pagina")
    public Pagina<Prestamo> pagina(@RequestParam(defaultValue = "") String q,
                                   @RequestParam(defaultValue = "TODOS") String estado,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "10") int tamano) {
        return servicio.buscar(q, estado, pagina, tamano);
    }

    @GetMapping("/{id}")
    public Prestamo obtener(@PathVariable Long id) { return servicio.obtener(id); }

    @PostMapping
    public Prestamo crear(@Valid @RequestBody NuevoPrestamo dato) {
        return servicio.crear(dato.libroId(), dato.usuarioId(), dato.fechaEstimada(), dato.observacion());
    }

    @PutMapping("/{id}")
    public Prestamo actualizar(@PathVariable Long id, @Valid @RequestBody CambioPrestamo dato) {
        return servicio.actualizar(id, dato.fechaEstimada(), dato.observacion());
    }

    @PutMapping("/{id}/devolver")
    public Prestamo devolver(@PathVariable Long id) { return servicio.devolver(id); }

    @PutMapping("/{id}/pagar-multa")
    public Prestamo pagarMulta(@PathVariable Long id) { return servicio.pagarMulta(id); }

    @DeleteMapping("/{id}")
    public void eliminar(@PathVariable Long id) { servicio.eliminar(id); }

    private Long idDe(Principal principal) {
        return usuarios.findByEmail(principal.getName()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado")).getId();
    }
}
