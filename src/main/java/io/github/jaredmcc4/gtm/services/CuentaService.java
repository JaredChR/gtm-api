package io.github.jaredmcc4.gtm.services;

/**
 * Eliminación de cuenta con confirmación de credenciales y limpieza asociada.
 */
public interface CuentaService {

    void eliminarCuenta(Long usuarioId, String passwordActual);
}
