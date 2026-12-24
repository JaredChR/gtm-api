package io.github.jaredmcc4.gtm.exception;

import lombok.Getter;

/** Se superó un límite de uso; se responde 429 con {@code Retry-After}. */
@Getter
public class DemasiadasSolicitudesException extends RuntimeException {

    private final long segundosDeEspera;

    public DemasiadasSolicitudesException(long segundosDeEspera) {
        super("Demasiadas solicitudes. Intenta nuevamente más tarde.");
        this.segundosDeEspera = segundosDeEspera;
    }
}