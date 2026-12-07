package com.example.biblioteca.controlador;

import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Convierte los errores en respuestas JSON {"error": "mensaje"} para que el frontend
 * pueda mostrar al usuario el motivo exacto. Nunca se envía el stack trace al cliente.
 */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    private final String tamanoMaximoPortada;

    public ManejadorErrores(@Value("${spring.servlet.multipart.max-file-size:5MB}") String tamanoMaximoPortada) {
        this.tamanoMaximoPortada = tamanoMaximoPortada;
    }

    /** Errores de negocio lanzados por los servicios (reglas de préstamo, validaciones, etc.). */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> negocio(ResponseStatusException ex) {
        String mensaje = ex.getReason() != null ? ex.getReason() : "No se pudo completar la operación";
        return error(ex.getStatusCode(), mensaje);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> duplicado() {
        return error(HttpStatus.CONFLICT,
                "Ya existe un registro con esos datos (correo, DNI, código, ISBN o nombre repetido).");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> datoIncorrecto(MethodArgumentNotValidException ex) {
        // Los mensajes propios empiezan con mayúscula; los genéricos de Bean Validation, no.
        String detalle = ex.getBindingResult().getFieldErrors().stream()
                .map(e -> {
                    String m = e.getDefaultMessage();
                    return m != null && !m.isEmpty() && Character.isUpperCase(m.charAt(0))
                            ? m : "Revisa el campo «" + e.getField() + "»";
                })
                .distinct()
                .collect(Collectors.joining(". "));
        return error(HttpStatus.BAD_REQUEST, detalle.isBlank() ? "Revisa los campos obligatorios" : detalle);
    }

    /** JSON mal formado o con un valor de tipo incorrecto (por ejemplo, una fecha inválida). */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> jsonInvalido() {
        return error(HttpStatus.BAD_REQUEST,
                "Los datos enviados no tienen un formato válido. Revisa los campos e inténtalo de nuevo.");
    }

    /** Parámetro de la URL con tipo incorrecto, por ejemplo /libros/abc en lugar de /libros/5. */
    @ExceptionHandler(TypeMismatchException.class)
    public ResponseEntity<Map<String, String>> parametroInvalido() {
        return error(HttpStatus.BAD_REQUEST, "La solicitud no es válida. Revisa los datos enviados.");
    }

    /** Portada (u otro archivo) más grande de lo permitido en spring.servlet.multipart.*. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> archivoMuyGrande() {
        return error(HttpStatus.BAD_REQUEST,
                "La imagen es demasiado grande. El tamaño máximo permitido es " + tamanoMaximoPortada + ".");
    }

    /** Ruta que no existe en la API. */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<Map<String, String>> rutaInexistente() {
        return error(HttpStatus.NOT_FOUND, "No se encontró el recurso solicitado.");
    }

    /**
     * Cualquier otro error. Los errores propios de Spring MVC (método no permitido, parámetro con
     * tipo incorrecto, etc.) conservan su código 4xx; el resto es un fallo inesperado: se registra
     * en el log con su stack trace y al cliente solo se le envía un mensaje general.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> inesperado(Exception ex) {
        if (ex instanceof ErrorResponse respuesta && respuesta.getStatusCode().is4xxClientError()) {
            return error(respuesta.getStatusCode(), mensajeCliente(respuesta.getStatusCode()));
        }
        if (causadoPorPaqueteGrande(ex)) {
            log.error("MySQL rechazó la consulta por max_allowed_packet. Súbelo a 16M en my.ini ([mysqld]).", ex);
            return error(HttpStatus.BAD_REQUEST,
                    "La base de datos no acepta una imagen tan grande. Usa una imagen más liviana.");
        }
        log.error("Error no controlado", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Ocurrió un error interno. Inténtalo más tarde.");
    }

    /** PacketTooBigException del driver de MySQL (se compara por nombre: el driver es de runtime). */
    private static boolean causadoPorPaqueteGrande(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t.getClass().getSimpleName().equals("PacketTooBigException")) return true;
            if (t.getCause() == t) break;
        }
        return false;
    }

    private static String mensajeCliente(HttpStatusCode estado) {
        return switch (estado.value()) {
            case 404 -> "No se encontró el recurso solicitado.";
            case 405 -> "Operación no permitida en esta ruta.";
            case 415 -> "Formato de datos no soportado.";
            default -> "La solicitud no es válida. Revisa los datos enviados.";
        };
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatusCode estado, String mensaje) {
        return ResponseEntity.status(estado).body(Map.of("error", mensaje));
    }
}
