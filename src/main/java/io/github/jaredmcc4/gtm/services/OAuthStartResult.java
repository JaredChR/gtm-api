package io.github.jaredmcc4.gtm.services;

/**
 * Resultado interno del inicio OAuth: URL a la que redirigir y valor opaco
 * para la cookie HttpOnly que vincula el flujo al navegador.
 */
public record OAuthStartResult(String authorizationUrl, String bindingValue, long expiresInSeconds) {
}
