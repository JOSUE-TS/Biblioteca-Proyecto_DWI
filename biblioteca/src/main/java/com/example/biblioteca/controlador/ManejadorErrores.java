package com.example.biblioteca.controlador;

import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Convierte los errores en respuestas JSON {"error": "mensaje"} para que el frontend
 * pueda mostrar al usuario el motivo exacto.
 */
@RestControllerAdvice
public class ManejadorErrores {

    /** Errores de negocio lanzados por los servicios (reglas de préstamo, validaciones, etc.). */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> negocio(ResponseStatusException ex) {
        String mensaje = ex.getReason() != null ? ex.getReason() : "No se pudo completar la operación";
        return ResponseEntity.status(ex.getStatusCode()).body(Map.of("error", mensaje));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> duplicado() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error",
                "Ya existe un registro con esos datos (correo, código, ISBN o nombre repetido)."));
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
        return ResponseEntity.badRequest().body(Map.of("error",
                detalle.isBlank() ? "Revisa los campos obligatorios" : detalle));
    }
}
