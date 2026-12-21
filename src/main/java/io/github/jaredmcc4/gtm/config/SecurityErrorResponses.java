package io.github.jaredmcc4.gtm.config;

import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CsrfException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Respuestas de los rechazos de la cadena de filtros de Spring Security con el
 * mismo sobre {@link ApiResponse} y {@code codigo} estable que el resto de la
 * API (ADR-0009). Delegan primero en los manejadores Bearer estándar para
 * conservar el estado HTTP y la cabecera {@code WWW-Authenticate} (RFC 6750) de v1.
 */
final class SecurityErrorResponses {

    private SecurityErrorResponses() {
    }

    static AuthenticationEntryPoint authenticationEntryPoint(ObjectMapper objectMapper) {
        BearerTokenAuthenticationEntryPoint delegate = new BearerTokenAuthenticationEntryPoint();
        return (request, response, ex) -> {
            delegate.commence(request, response, ex);
            write(objectMapper, response, CodigoError.SESSION_INVALID, "Sesión requerida, inválida o expirada.");
        };
    }

    static AccessDeniedHandler accessDeniedHandler(ObjectMapper objectMapper) {
        BearerTokenAccessDeniedHandler delegate = new BearerTokenAccessDeniedHandler();
        return (HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex) -> {
            delegate.handle(request, response, ex);
            if (ex instanceof CsrfException) {
                write(objectMapper, response, CodigoError.CSRF_INVALID, "Token CSRF ausente o inválido.");
            } else {
                write(objectMapper, response, CodigoError.ACCESS_DENIED,
                        "No cuenta con el permiso para acceder al recurso.");
            }
        };
    }

    private static void write(ObjectMapper objectMapper, HttpServletResponse response, String codigo, String mensaje)
            throws IOException {
        if (response.isCommitted()) {
            return;
        }
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getWriter(), ApiResponse.error(codigo, mensaje, null));
    }
}
