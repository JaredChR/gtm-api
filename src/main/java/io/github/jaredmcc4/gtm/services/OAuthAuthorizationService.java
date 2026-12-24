package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;

import java.util.List;

/**
 * Flujo OAuth v2 gestionado por servidor con state de un solo uso, binding
 * de navegador, PKCE e identidades externas estables.
 */
public interface OAuthAuthorizationService {

    OAuthStartResult iniciar(OAuthProvider provider, Long linkUsuarioId);

    /** Proveedores vinculados a la cuenta; no expone identificadores externos. */
    List<OAuthProvider> proveedoresVinculados(Long usuarioId);

    Usuario completar(
            OAuthProvider provider,
            String code,
            String state,
            String bindingCookie,
            Long usuarioAutenticadoId);
}
