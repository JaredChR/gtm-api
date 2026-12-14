package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.config.OAuthProviderProperties;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.OAuthUserInfo;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Intercambia el authorization code con PKCE y extrae una identidad externa
 * verificada (subject inmutable y correo verificado).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthProviderClientImpl implements OAuthProviderClient {

    private final RestClient.Builder restClientBuilder;

    @Override
    public OAuthUserInfo intercambiarYObtenInfo(
            OAuthProvider provider,
            OAuthProviderProperties.Provider configuracion,
            String code,
            String redirectUri,
            String codeVerifier) {
        String accessToken = intercambiarCodigo(provider, configuracion, code, redirectUri, codeVerifier);
        return provider == OAuthProvider.GOOGLE
                ? obtenerPerfilGoogle(configuracion, accessToken)
                : obtenerPerfilGithub(configuracion, accessToken);
    }

    private String intercambiarCodigo(
            OAuthProvider provider,
            OAuthProviderProperties.Provider configuracion,
            String code,
            String redirectUri,
            String codeVerifier) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("client_id", configuracion.getClientId());
        form.add("client_secret", configuracion.getClientSecret());
        form.add("code", code);
        form.add("redirect_uri", redirectUri);
        form.add("code_verifier", codeVerifier);
        if (provider != OAuthProvider.GITHUB) {
            form.add("grant_type", "authorization_code");
        }

        Map<String, Object> tokenResponse;
        try {
            tokenResponse = restClientBuilder.build()
                    .post()
                    .uri(configuracion.getTokenUri())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException e) {
            log.warn("Intercambio de código OAuth fallido para {}: {}", provider, e.getClass().getSimpleName());
            throw new UnauthorizedException("No se pudo completar la autenticación con el proveedor OAuth.");
        }

        if (tokenResponse == null || !StringUtils.hasText(texto(tokenResponse.get("access_token")))) {
            log.warn("El proveedor OAuth {} no devolvió access_token", provider);
            throw new UnauthorizedException("No se pudo completar la autenticación con el proveedor OAuth.");
        }
        return texto(tokenResponse.get("access_token"));
    }

    private OAuthUserInfo obtenerPerfilGoogle(OAuthProviderProperties.Provider configuracion, String accessToken) {
        Map<String, Object> perfil = obtenerJson(configuracion.getUserInfoUri(),
                HttpHeaders.AUTHORIZATION, "Bearer " + accessToken, OAuthProvider.GOOGLE);
        if (perfil == null) {
            throw new UnauthorizedException("No se pudo obtener el perfil de Google.");
        }
        String subject = texto(perfil.get("sub"));
        String email = texto(perfil.get("email"));
        boolean verificado = Boolean.TRUE.equals(perfil.get("email_verified"))
                || "true".equalsIgnoreCase(texto(perfil.get("email_verified")));
        if (!StringUtils.hasText(subject) || !StringUtils.hasText(email) || !verificado) {
            throw new IllegalArgumentException("El proveedor no devolvió un correo verificado.");
        }
        String nombre = texto(perfil.get("name"));
        if (!StringUtils.hasText(nombre)) {
            nombre = texto(perfil.get("given_name"));
        }
        return new OAuthUserInfo(normalizarEmail(email),
                StringUtils.hasText(nombre) ? nombre.trim() : normalizarEmail(email), subject);
    }

    private OAuthUserInfo obtenerPerfilGithub(OAuthProviderProperties.Provider configuracion, String accessToken) {
        Map<String, Object> perfil = obtenerJson(configuracion.getUserInfoUri(),
                HttpHeaders.AUTHORIZATION, "token " + accessToken, OAuthProvider.GITHUB);
        if (perfil == null) {
            throw new UnauthorizedException("No se pudo obtener el perfil de GitHub.");
        }
        String subject = texto(perfil.get("id"));
        if (!StringUtils.hasText(subject)) {
            throw new UnauthorizedException("GitHub no devolvió un identificador estable.");
        }
        if (!StringUtils.hasText(configuracion.getEmailsUri())) {
            throw new IllegalArgumentException("La configuración de correos de GitHub está incompleta.");
        }

        List<Map<String, Object>> emails;
        try {
            emails = restClientBuilder.build()
                    .get()
                    .uri(configuracion.getEmailsUri())
                    .accept(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.AUTHORIZATION, "token " + accessToken)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException e) {
            log.warn("Consulta de correos GitHub fallida: {}", e.getClass().getSimpleName());
            throw new UnauthorizedException("No se pudo verificar el correo de GitHub.");
        }
        String email = emailVerificadoGithub(emails);
        if (!StringUtils.hasText(email)) {
            throw new IllegalArgumentException("GitHub no devolvió un correo verificado.");
        }

        String nombre = texto(perfil.get("name"));
        if (!StringUtils.hasText(nombre)) {
            nombre = texto(perfil.get("login"));
        }
        return new OAuthUserInfo(normalizarEmail(email),
                StringUtils.hasText(nombre) ? nombre.trim() : normalizarEmail(email), subject);
    }

    private String emailVerificadoGithub(List<Map<String, Object>> emails) {
        if (emails == null || emails.isEmpty()) {
            return null;
        }
        return emails.stream()
                .filter(correo -> Boolean.TRUE.equals(correo.get("verified")))
                .filter(correo -> Boolean.TRUE.equals(correo.get("primary")))
                .map(correo -> texto(correo.get("email")))
                .filter(StringUtils::hasText)
                .findFirst()
                .orElseGet(() -> emails.stream()
                        .filter(correo -> Boolean.TRUE.equals(correo.get("verified")))
                        .map(correo -> texto(correo.get("email")))
                        .filter(StringUtils::hasText)
                        .findFirst()
                        .orElse(null));
    }

    private Map<String, Object> obtenerJson(String uri, String cabecera, String valor, OAuthProvider provider) {
        try {
            return restClientBuilder.build()
                    .get()
                    .uri(uri)
                    .accept(MediaType.APPLICATION_JSON)
                    .header(cabecera, valor)
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {});
        } catch (RestClientException e) {
            log.warn("Consulta de perfil OAuth fallida para {}: {}", provider, e.getClass().getSimpleName());
            throw new UnauthorizedException("No se pudo obtener el perfil del proveedor OAuth.");
        }
    }

    private static String texto(Object valor) {
        return valor == null ? "" : Objects.toString(valor, "").trim();
    }

    private static String normalizarEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
