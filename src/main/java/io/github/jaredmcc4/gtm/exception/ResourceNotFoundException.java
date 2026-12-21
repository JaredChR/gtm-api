package io.github.jaredmcc4.gtm.exception;

public class ResourceNotFoundException extends RuntimeException implements ErrorConCodigo {

    private final String codigo;

    /**
     * Excepcion para indicar que un recurso de dominio (tarea, subtarea, etiqueta, etc.) no existe.
     *
     * @param message mensaje descriptivo
     */
    public ResourceNotFoundException(String message) {
        this(null, message);
    }

    /**
     * @param codigo  código estable de {@link CodigoError}
     * @param message mensaje descriptivo
     */
    public ResourceNotFoundException(String codigo, String message) {
        super(message);
        this.codigo = codigo;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }
}
