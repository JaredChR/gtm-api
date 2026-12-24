package io.github.jaredmcc4.gtm.exception;

/** El cuerpo de una solicitud sin archivos supera el tamaño admitido (413). */
public class CuerpoDemasiadoGrandeException extends RuntimeException {

    public static final String MENSAJE = "La solicitud es demasiado grande.";

    public CuerpoDemasiadoGrandeException() {
        super(MENSAJE);
    }
}