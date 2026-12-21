package io.github.jaredmcc4.gtm.exception;

/**
 * Regla de negocio incumplida (400) con código estable. Extiende
 * {@link IllegalArgumentException} para conservar el tratamiento existente.
 */
public class ReglaNegocioException extends IllegalArgumentException implements ErrorConCodigo {

    private final String codigo;

    public ReglaNegocioException(String codigo, String message) {
        super(message);
        this.codigo = codigo;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }
}
