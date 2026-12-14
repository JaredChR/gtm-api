package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.config.OAuthProviderProperties;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.OAuthUserInfo;

/**
 * Cliente saliente de proveedores OAuth2/OpenID con intercambio PKCE.
 */
public interface OAuthProviderClient {

    OAuthUserInfo intercambiarYObtenInfo(
            OAuthProvider provider,
            OAuthProviderProperties.Provider configuracion,
            String code,
            String redirectUri,
            String codeVerifier);
}
