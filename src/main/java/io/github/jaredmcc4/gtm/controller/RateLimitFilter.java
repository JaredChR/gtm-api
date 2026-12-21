package io.github.jaredmcc4.gtm.controller;

import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.services.RateLimiterService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Aplica límites de abuso por IP remota y endpoint de autenticación sensible.
 * No confía en cabeceras reenviadas para evitar evadir el límite falsificándolas.
 */
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> RUTAS_LIMITADAS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/registro",
            "/api/v1/auth/oauth/login",
            "/api/v1/auth/refresh",
            "/api/v2/auth/login",
            "/api/v2/auth/registro",
            "/api/v2/auth/refresh",
            "/api/v2/auth/recuperacion",
            "/api/v2/auth/restablecer",
            "/api/v2/auth/oauth/google/start",
            "/api/v2/auth/oauth/github/start",
            "/api/v2/auth/oauth/google/callback",
            "/api/v2/auth/oauth/github/callback",
            "/api/v2/auth/oauth/google/link/start",
            "/api/v2/auth/oauth/github/link/start"
    );

    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;

    @Value("${app.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${app.rate-limit.auth-window-seconds:60}")
    private long ventanaSegundos;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !RUTAS_LIMITADAS.contains(ruta(request));
    }

    private String ruta(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        return contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)
                ? uri.substring(contextPath.length())
                : uri;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String clave = request.getRemoteAddr() + "|" + ruta(request);
        if (!rateLimiterService.permitir(clave)) {
            response.setStatus(429);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(ventanaSegundos));
            objectMapper.writeValue(response.getWriter(),
                    ApiResponse.error(CodigoError.RATE_LIMITED,
                            "Demasiadas solicitudes. Intenta nuevamente más tarde.", null));
            return;
        }
        filterChain.doFilter(request, response);
    }
}
