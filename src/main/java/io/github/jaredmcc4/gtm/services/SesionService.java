package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.dto.auth.SesionActivaDto;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;

import java.util.List;

/**
 * Servicio de sesiones web v2 con refresh tokens hasheados, rotación y revocación.
 */
public interface SesionService {

    SesionTokens iniciarSesion(LoginRequest request, boolean dispositivoConocido);

    SesionTokens iniciarSesionParaUsuario(Usuario usuario);

    SesionTokens renovarSesion(String refreshToken);

    void cerrarSesion(String refreshToken);

    void revocarTodasLasSesiones(Long usuarioId);

    List<SesionActivaDto> listarSesionesActivas(Long usuarioId, String refreshTokenActual);

    void revocarSesion(Long usuarioId, Long sesionId);
}
