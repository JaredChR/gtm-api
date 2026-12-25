package io.github.jaredmcc4.gtm.services;

import jakarta.servlet.http.HttpServletResponse;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Construye y limpia las cookies de sesión. Las cookies de acceso y refresh
 * son HttpOnly; Secure y SameSite se configuran por entorno.
 */
@Service
@RequiredArgsConstructor
public class SesionCookieService {

    public static final String ACCESS_COOKIE = "gtm_session";
    public static final String REFRESH_COOKIE = "gtm_refresh";
    public static final String REFRESH_COOKIE_PATH = "/api/v2/auth"; // NOSONAR: ruta fija de la API v2
    public static final String DEVICE_COOKIE = "gtm_device";
    public static final String OAUTH_STATE_COOKIE = "gtm_oauth_state";
    public static final String OAUTH_COOKIE_PATH = "/api/v2/auth/oauth"; // NOSONAR: ruta fija de la API v2

    private final DispositivoConocidoService dispositivoConocidoService;

    @Value("${app.cookies.secure:false}")
    private boolean secure;

    @Value("${app.cookies.same-site:Lax}")
    private String sameSite;

    public void escribirCookies(HttpServletResponse response, SesionTokens tokens) {
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie(tokens.accessToken(), tokens.expiresIn()).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(tokens.refreshToken(), tokens.refreshTtl()).toString());
        escribirCookieDispositivo(response, tokens.usuario().getEmail());
    }

    /** Sobrevive al cierre de sesión: solo da un cupo de login propio, no acceso. */
    public void escribirCookieDispositivo(HttpServletResponse response, String email) {
        response.addHeader(HttpHeaders.SET_COOKIE,
                deviceCookie(dispositivoConocidoService.emitir(email), DispositivoConocidoService.VIGENCIA).toString());
    }

    public void limpiarCookieDispositivo(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, deviceCookie("", Duration.ZERO).toString());
    }

    public void limpiarCookies(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(ACCESS_COOKIE, "")
                .httpOnly(true).secure(secure).sameSite(sameSite).path("/").maxAge(Duration.ZERO).build().toString());
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).secure(secure).sameSite(sameSite).path(REFRESH_COOKIE_PATH).maxAge(Duration.ZERO).build().toString());
    }

    public void escribirCookieOAuth(HttpServletResponse response, String binding, Duration maxAge) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(OAUTH_STATE_COOKIE, binding)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(OAUTH_COOKIE_PATH)
                .maxAge(maxAge)
                .build()
                .toString());
    }

    public void limpiarCookieOAuth(HttpServletResponse response) {
        response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(OAUTH_STATE_COOKIE, "")
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(OAUTH_COOKIE_PATH)
                .maxAge(Duration.ZERO)
                .build()
                .toString());
    }

    private ResponseCookie deviceCookie(String valor, Duration maxAge) {
        return ResponseCookie.from(DEVICE_COOKIE, valor)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }

    private ResponseCookie accessCookie(String token, long jwtExpiration) {
        return ResponseCookie.from(ACCESS_COOKIE, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/")
                .maxAge(Duration.ofMillis(jwtExpiration))
                .build();
    }

    private ResponseCookie refreshCookie(String token, Duration ttl) {
        return ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(ttl)
                .build();
    }
}
