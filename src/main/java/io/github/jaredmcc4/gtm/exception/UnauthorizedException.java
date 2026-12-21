package io.github.jaredmcc4.gtm.exception;

public class UnauthorizedException extends RuntimeException implements ErrorConCodigo {

    private final String codigo;

    /**
     * Excepcion para indicar que el usuario autenticado no tiene permisos
     * o que no se proporciono un token valido.
     *
     * @param message detalle del motivo
     */
    public UnauthorizedException(String message) {
        this(null, message);
    }

    /**
     * @param codigo  código estable de {@link CodigoError}
     * @param message detalle del motivo
     */
    public UnauthorizedException(String codigo, String message) {
        super(message);
        this.codigo = codigo;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }
}
