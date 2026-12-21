package io.github.jaredmcc4.gtm.exception;

/**
 * Excepción que aporta un {@link CodigoError} específico. Si devuelve
 * {@code null}, el manejador global usa el código genérico de su tipo.
 */
public interface ErrorConCodigo {
    String getCodigo();
}
