package io.github.jaredmcc4.gtm.exception;

/**
 * Error de almacenamiento físico de adjuntos. No expone rutas internas al cliente.
 */
public class AlmacenamientoException extends RuntimeException {
    public AlmacenamientoException(String message) {
        super(message);
    }

    public AlmacenamientoException(String message, Throwable cause) {
        super(message, cause);
    }
}
