package io.github.jaredmcc4.gtm.exception;

import org.springframework.security.authentication.BadCredentialsException;

/**
 * Credenciales rechazadas (401) con un código que permite distinguir el caso,
 * por ejemplo la contraseña incorrecta al eliminar la cuenta.
 */
public class CredencialesInvalidasException extends BadCredentialsException implements ErrorConCodigo {

    private final String codigo;

    public CredencialesInvalidasException(String codigo, String message) {
        super(message);
        this.codigo = codigo;
    }

    @Override
    public String getCodigo() {
        return codigo;
    }
}
