package io.github.jaredmcc4.gtm.services;

import jakarta.servlet.http.HttpServletResponse;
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
public class SesionCookieService {

    public static final String ACCESS_COOKIE = "gtm_session";
    public static final String REFRESH_COOKIE = "gtm_refresh";
    public static final String REFRESH_COOKIE_PATH = "/api/v2/auth"; // NOSONAR: ruta fija de la API v2
    public static final String OAUTH_STATE_COOKIE = "gtm_oauth_state";
    public static final String OAUTH_COOKIE_PATH = "/api/v2/auth/oauth"; // NOSONAR: ruta fija de la API v2

    @Value("${app.cookies.secure:false}")
    private boolean secure;

    @Value("${app.cookies.same-site:Lax}")
    private String sameSite;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    @Value("${app.session.refresh-expiration-days:30}")
    private long refreshExpirationDays;

    public void escribirCookies(HttpServletResponse response, String accessToken, String refreshToken) {
        response.addHeader(HttpHeaders.SET_COOKIE, accessCookie(accessToken).toString());
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie(refreshToken).toString());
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

    private ResponseCookie accessCookie(String token) {
        return ResponseCookie.from(ACCESS_COOKIE, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path("/")
                .maxAge(Duration.ofMillis(jwtExpiration))
                .build();
    }

    private ResponseCookie refreshCookie(String token) {
        return ResponseCookie.from(REFRESH_COOKIE, token)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(REFRESH_COOKIE_PATH)
                .maxAge(Duration.ofDays(refreshExpirationDays))
                .build();
    }
}
