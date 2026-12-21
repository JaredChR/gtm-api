package io.github.jaredmcc4.gtm.controller;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * Anuncia la retirada de {@code /api/v1/**} (ADR-0010): {@code Deprecation}
 * (RFC 9745), {@code Sunset} (RFC 8594) y un enlace a la guía de migración.
 * Las cabeceras se fijan antes de la cadena para que también acompañen a los
 * rechazos 401/403 y a los errores.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class ApiV1DeprecationFilter extends OncePerRequestFilter {

    /** Fecha desde la que v1 está deprecada (publicación de la API 2.0.0). */
    static final Instant DEPRECATED_SINCE = Instant.parse("2026-12-21T00:00:00Z");
    /** Fecha a partir de la cual v1 deja de estar disponible. */
    static final Instant SUNSET = Instant.parse("2027-04-20T00:00:00Z");

    private static final String MIGRATION_GUIDE =
            "https://github.com/JaredChR/gtm-api/blob/main/docs/api/v1-migration.md";
    private static final String PREFIX = "/api/v1/";

    private static final String DEPRECATION = "@" + DEPRECATED_SINCE.getEpochSecond();
    private static final String SUNSET_HEADER =
            DateTimeFormatter.RFC_1123_DATE_TIME.format(SUNSET.atOffset(ZoneOffset.UTC));
    private static final String LINK = "<" + MIGRATION_GUIDE + ">; rel=\"deprecation\"; type=\"text/html\"";

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith(PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        response.setHeader("Deprecation", DEPRECATION);
        response.setHeader("Sunset", SUNSET_HEADER);
        response.addHeader("Link", LINK);
        filterChain.doFilter(request, response);
    }
}
