package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;

import java.util.List;

/**
 * Flujo OAuth v2 gestionado por servidor con state de un solo uso, binding
 * de navegador, PKCE e identidades externas estables.
 */
public interface OAuthAuthorizationService {

    OAuthStartResult iniciar(OAuthProvider provider, Long linkUsuarioId);

    /** Proveedores vinculados a la cuenta; no expone identificadores externos. */
    List<OAuthProvider> proveedoresVinculados(Long usuarioId);

    /** Quita el acceso mediante el proveedor; la contraseña y las sesiones no cambian. */
    void desvincular(Long usuarioId, OAuthProvider provider);

    SesionTokens completar(
            OAuthProvider provider,
            String code,
            String state,
            String bindingCookie,
            Long usuarioAutenticadoId,
            String refreshToken);
}
