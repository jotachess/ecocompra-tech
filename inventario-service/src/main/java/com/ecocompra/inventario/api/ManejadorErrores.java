package com.ecocompra.inventario.api;

import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import jakarta.servlet.http.HttpServletRequest;
import com.ecocompra.inventario.api.InventarioDtos.ErrorRespuesta;

/** Respuestas de error JSON uniformes, sin trazas ni sentencias SQL. */
@RestControllerAdvice
public class ManejadorErrores {

    private static final Logger log = LoggerFactory.getLogger(ManejadorErrores.class);

    @ExceptionHandler(InventarioService.ProductoNoEncontradoException.class)
    ResponseEntity<ErrorRespuesta> noEncontrado(RuntimeException ex, HttpServletRequest req) {
        return error(HttpStatus.NOT_FOUND, ex.getMessage(), req);
    }

    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class})
    ResponseEntity<ErrorRespuesta> solicitudInvalida(Exception ex, HttpServletRequest req) {
        String mensaje = ex instanceof IllegalArgumentException ? ex.getMessage() : "Parámetro con formato inválido.";
        return error(HttpStatus.BAD_REQUEST, mensaje, req);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    ResponseEntity<ErrorRespuesta> metodo(Exception ex, HttpServletRequest req) {
        return error(HttpStatus.METHOD_NOT_ALLOWED, "El servicio de inventario solo permite consultas GET.", req);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    ResponseEntity<ErrorRespuesta> ruta(Exception ex, HttpServletRequest req) {
        return error(HttpStatus.NOT_FOUND, "Ruta no encontrada.", req);
    }

    @ExceptionHandler(DataAccessException.class)
    ResponseEntity<ErrorRespuesta> baseDeDatos(DataAccessException ex, HttpServletRequest req) {
        log.error("No se pudo consultar la base de datos de inventario", ex);
        return error(HttpStatus.SERVICE_UNAVAILABLE, "La base de datos de inventario no está disponible.", req);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorRespuesta> inesperado(Exception ex, HttpServletRequest req) {
        log.error("Error no controlado en inventario-service", ex);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Error interno del servicio de inventario.", req);
    }

    private ResponseEntity<ErrorRespuesta> error(HttpStatus status, String mensaje, HttpServletRequest req) {
        return ResponseEntity.status(status).body(new ErrorRespuesta(LocalDateTime.now(), status.value(),
                status.getReasonPhrase(), mensaje, req.getRequestURI()));
    }
}
