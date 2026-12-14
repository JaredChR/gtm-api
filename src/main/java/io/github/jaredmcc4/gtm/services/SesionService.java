package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;

/**
 * Servicio de sesiones web v2 con refresh tokens hasheados, rotación y revocación.
 */
public interface SesionService {

    SesionTokens iniciarSesion(LoginRequest request);

    SesionTokens renovarSesion(String refreshToken);

    void cerrarSesion(String refreshToken);

    void revocarTodasLasSesiones(Long usuarioId);
}
