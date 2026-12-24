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
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/**
 * Aplica límites de abuso por IP remota y endpoint de autenticación sensible, y
 * por cuenta en el resto de peticiones autenticadas (varias personas pueden compartir IP).
 * Se ejecuta dentro de la cadena de Spring Security, con la identidad ya resuelta.
 * No confía en cabeceras reenviadas para evitar evadir el límite falsificándolas.
 */
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> RUTAS_LIMITADAS = Set.of(
            "/api/v1/auth/login",
            "/api/v1/auth/registro",
            "/api/v1/auth/oauth/login",
            "/api/v2/auth/login",
            "/api/v2/auth/registro",
            "/api/v2/auth/recuperacion",
            "/api/v2/auth/restablecer",
            "/api/v2/auth/oauth/google/start",
            "/api/v2/auth/oauth/github/start",
            "/api/v2/auth/oauth/google/callback",
            "/api/v2/auth/oauth/github/callback",
            "/api/v2/auth/oauth/google/link/start",
            "/api/v2/auth/oauth/github/link/start",
            // Comprueban la contraseña de una sesión ya abierta.
            "/api/v1/usuarios/cambiar-password",
            "/api/v2/usuarios/cambiar-password",
            "/api/v2/auth/cuenta/eliminar"
    );

    /**
     * También por IP, pero con más cupo: el token es aleatorio y no se adivina, y toda
     * visita sin sesión pasa por aquí. Un 429 cerraría la sesión de quien comparte red.
     */
    private static final Set<String> RUTAS_RENOVACION = Set.of("/api/v1/auth/refresh", "/api/v2/auth/refresh");

    private static final Set<String> METODOS_ESCRITURA = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final RateLimiterService rateLimiterService;
    private final ObjectMapper objectMapper;

    @Value("${app.rate-limit.enabled:true}")
    private boolean enabled;

    @Value("${app.rate-limit.refresh-requests:300}")
    private int maxRenovaciones;

    @Value("${app.rate-limit.write-requests:120}")
    private int maxEscrituras;

    @Value("${app.rate-limit.read-requests:600}")
    private int maxLecturas;

    @Value("${app.rate-limit.auth-window-seconds:60}")
    private long ventanaSegundos;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !ruta(request).startsWith("/api/");
    }

    private boolean permitida(HttpServletRequest request) {
        String ruta = ruta(request);
        if (RUTAS_LIMITADAS.contains(ruta)) {
            return rateLimiterService.permitir(request.getRemoteAddr() + "|" + ruta);
        }
        if (RUTAS_RENOVACION.contains(ruta)) {
            return rateLimiterService.permitir(request.getRemoteAddr() + "|" + ruta, maxRenovaciones);
        }
        Authentication autenticacion = SecurityContextHolder.getContext().getAuthentication();
        if (autenticacion == null || autenticacion instanceof AnonymousAuthenticationToken) {
            return true;
        }
        return METODOS_ESCRITURA.contains(request.getMethod())
                ? rateLimiterService.permitir("escritura|" + autenticacion.getName(), maxEscrituras)
                : rateLimiterService.permitir("lectura|" + autenticacion.getName(), maxLecturas);
    }

    /** Ruta decodificada, como la resuelve Spring MVC: {@code /auth/%6Cogin} también es el login. */
    private String ruta(HttpServletRequest request) {
        return UrlPathHelper.defaultInstance.getPathWithinApplication(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (!permitida(request)) {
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
