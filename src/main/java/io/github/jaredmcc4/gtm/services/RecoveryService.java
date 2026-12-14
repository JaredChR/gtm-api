package io.github.jaredmcc4.gtm.services;

/**
 * Recuperación de contraseña mediante token opaco de un solo uso.
 */
public interface RecoveryService {

    void solicitarRecuperacion(String email);

    void restablecerPassword(String rawToken, String nuevaPassword);
}
