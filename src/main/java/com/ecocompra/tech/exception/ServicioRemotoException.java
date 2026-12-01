package com.ecocompra.tech.exception;

import org.springframework.http.HttpStatus;

/** Error al consultar un servicio externo (Actividad 07): conserva el código HTTP que se devolverá al cliente. */
public class ServicioRemotoException extends RuntimeException {

    private final HttpStatus status;

    public ServicioRemotoException(HttpStatus status, String mensaje) {
        super(mensaje);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
