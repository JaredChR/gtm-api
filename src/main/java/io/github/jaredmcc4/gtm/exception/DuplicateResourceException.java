package io.github.jaredmcc4.gtm.exception;

public class DuplicateResourceException extends RuntimeException implements ErrorConCodigo {

    private final String codigo;

    /**
     * Excepcion lanzada cuando se intenta crear un recurso ya existente
     * (por ejemplo, etiqueta o usuario con el mismo identificador unico).
     *
     * @param message detalle del conflicto
     */
    public DuplicateResourceException(String message) {
        this(null, message);
    }

    /**
     * @param codigo  código estable de {@link CodigoError}
     * @param message detalle del conflicto
     */
    public DuplicateResourceException(String codigo, String message) {
        super(message);
        this.codigo = codigo;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }
}
