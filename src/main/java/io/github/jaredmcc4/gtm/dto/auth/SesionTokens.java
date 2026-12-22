package io.github.jaredmcc4.gtm.dto.auth;

import io.github.jaredmcc4.gtm.domain.Usuario;

/**
 * Resultado interno de emitir o renovar una sesión. Los tokens se envían
 * exclusivamente mediante cookies HttpOnly y nunca se serializan al cliente.
 */
public record SesionTokens(String accessToken, String refreshToken, long expiresIn,
                           java.time.Duration refreshTtl, Usuario usuario) {
}
