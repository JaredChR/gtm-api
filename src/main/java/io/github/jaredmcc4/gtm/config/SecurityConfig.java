package io.github.jaredmcc4.gtm.config;

import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.controller.ApiV1DeprecationFilter;
import io.github.jaredmcc4.gtm.controller.RateLimitFilter;
import io.github.jaredmcc4.gtm.controller.RequestCorrelationFilter;
import io.github.jaredmcc4.gtm.controller.RequestSizeFilter;
import io.github.jaredmcc4.gtm.services.RateLimiterService;
import io.github.jaredmcc4.gtm.util.JwtKeyUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.session.NullAuthenticatedSessionStrategy;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import javax.crypto.SecretKey;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /**
     * Secreto HMAC usado para firmar y validar los JWT generados por el backend.
     * Debe tener al menos 256 bits (32 caracteres) para usar HS256 de forma segura.
     */
    @Value("${jwt.secret}")
    private String jwtSecret;

    /**
     * Lista de origenes permitidos para CORS, separada por comas.
     */
    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;

    @Value("${app.cookies.secure:false}")
    private boolean secureCookies;

    @Value("${app.cookies.same-site:Lax}")
    private String sameSite;

    /**
     * Construye el decodificador JWT con el secreto configurado. Valida que el
     * secreto cumpla el tamano minimo requerido por HS256.
     *
     * @return instancia de {@link JwtDecoder} basada en Nimbus
     * @throws IllegalArgumentException si el secreto tiene menos de 32 bytes
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        SecretKey key = JwtKeyUtils.buildSecretKey(jwtSecret);
        return NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    /**
     * Define la cadena principal de filtros de Spring Security:
     * <ul>
     *     <li>Habilita CORS y deshabilita CSRF (API stateless).</li>
     *     <li>Configura sesiones sin estado.</li>
     *     <li>Declara endpoints publicos y restringidos por rol.</li>
     *     <li>Activa el modo Resource Server con JWT.</li>
     * </ul>
     *
     * @param http configuracion HTTP mutable proporcionada por Spring Security
     * @param jwtAuthenticationConverter convertidor de roles desde el claim {@code roles}
     * @return filtro de seguridad completamente configurado
     */
    @Bean
    public RequestCorrelationFilter requestCorrelationFilter() {
        return new RequestCorrelationFilter();
    }

    @Bean
    public ApiV1DeprecationFilter apiV1DeprecationFilter() {
        return new ApiV1DeprecationFilter();
    }

    @Bean
    public RequestSizeFilter requestSizeFilter(ObjectMapper objectMapper) {
        return new RequestSizeFilter(objectMapper);
    }

    @Bean
    public RateLimitFilter rateLimitFilter(RateLimiterService rateLimiterService, ObjectMapper objectMapper) {
        return new RateLimitFilter(rateLimiterService, objectMapper);
    }

    @Bean
    public CookieSessionAuthenticationFilter cookieSessionAuthenticationFilter(
            JwtDecoder jwtDecoder,
            JwtAuthenticationConverter jwtAuthenticationConverter) {
        return new CookieSessionAuthenticationFilter(jwtDecoder, jwtAuthenticationConverter);
    }

    @Bean
    public SecurityFilterChain sfc(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            CookieSessionAuthenticationFilter cookieSessionAuthenticationFilter,
            ObjectMapper objectMapper) {
        // Rechazos de la cadena con el sobre ApiResponse y código estable (ADR-0009).
        var authenticationEntryPoint = SecurityErrorResponses.authenticationEntryPoint(objectMapper);
        var accessDeniedHandler = SecurityErrorResponses.accessDeniedHandler(objectMapper);
        // El token CSRF debe ser legible por el SPA para enviarlo en X-XSRF-TOKEN.
        CookieCsrfTokenRepository csrfRepository = CookieCsrfTokenRepository.withHttpOnlyFalse(); // NOSONAR
        csrfRepository.setCookieCustomizer(builder -> builder.sameSite(sameSite).secure(secureCookies));
        CsrfTokenRequestAttributeHandler csrfHandler = new CsrfTokenRequestAttributeHandler();

        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // v1 usa Bearer sin estado; v2 usa cookies y exige CSRF en escrituras.
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfRepository)
                        .csrfTokenRequestHandler(csrfHandler)
                        // La autenticación por cookie se resuelve en cada petición;
                        // no se rota ni expira la cookie CSRF del SPA tras lecturas.
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy())
                        // v1 es una API Bearer sin cookies; v2 mantiene CSRF activo.
                        .ignoringRequestMatchers("/api/v1/**") // NOSONAR
                )
                // La sesión es stateless por cookies propias: no aplicar la estrategia
                // de sesión por defecto, que expiraría la cookie CSRF tras cada lectura.
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                        .sessionAuthenticationStrategy(new NullAuthenticatedSessionStrategy()))
                .authorizeHttpRequests(auth -> auth
                        // Públicos v1
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        // Públicos v2 (login, registro, refresh, logout y obtención de CSRF)
                        .requestMatchers(
                                "/api/v2/auth/registro",
                                "/api/v2/auth/login",
                                "/api/v2/auth/refresh",
                                "/api/v2/auth/logout",
                                "/api/v2/auth/csrf",
                                "/api/v2/auth/recuperacion",
                                "/api/v2/auth/restablecer",
                                "/api/v2/auth/oauth/*/start",
                                "/api/v2/auth/oauth/*/callback"
                        ).permitAll()
                        .requestMatchers("/actuator/health").permitAll()
                        .requestMatchers("/swagger-ui/**", "/v3/api-docs/**", "/swagger-ui.html").permitAll()

                        // Restringidos para ADMIN
                        .requestMatchers("/actuator/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/admin/**", "/api/v2/admin/**").hasRole("ADMIN")

                        // Requieren autenticación y rol USER
                        .requestMatchers("/api/v1/tareas/**", "/api/v2/tareas/**").hasRole("USER")
                        .requestMatchers("/api/v1/etiquetas/**", "/api/v2/etiquetas/**").hasRole("USER")
                        .requestMatchers("/api/v1/subtareas/**", "/api/v2/subtareas/**").hasRole("USER")
                        .requestMatchers("/api/v1/usuarios/**", "/api/v2/usuarios/**").hasRole("USER")
                        .requestMatchers("/api/v1/adjuntos/**", "/api/v2/adjuntos/**").hasRole("USER")
                        .requestMatchers("/api/v2/recordatorios/**").hasRole("USER")
                        .requestMatchers("/api/v2/auth/sesion", "/api/v2/auth/identidades/**", "/api/v2/auth/cuenta/**").hasRole("USER")
                        .requestMatchers("/api/v2/auth/oauth/*/link/start").hasRole("USER")

                        .anyRequest().authenticated()
                )
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                )
                .addFilterBefore(cookieSessionAuthenticationFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /**
     * Configura CORS permitiendo los origenes listados, metodos comunes y cabeceras genericas.
     *
     * @return {@link CorsConfigurationSource} con reglas aplicables a /api/**
     */
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration corsConfig = new CorsConfiguration();
        corsConfig.setAllowedOrigins(parseAllowedOrigins());
        corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS"));
        corsConfig.setAllowedHeaders(List.of("*"));
        corsConfig.setAllowCredentials(true);
        corsConfig.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", corsConfig);
        return source;
    }

    /**
     * Convierte el claim {@code roles} del JWT en autoridades Spring con prefijo {@code ROLE_}.
     *
     * @return convertidor de autenticacion JWT
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter = new JwtGrantedAuthoritiesConverter();
        grantedAuthoritiesConverter.setAuthoritiesClaimName("roles");
        grantedAuthoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter jwtAuthenticationConverter = new JwtAuthenticationConverter();
        jwtAuthenticationConverter.setJwtGrantedAuthoritiesConverter(grantedAuthoritiesConverter);
        return jwtAuthenticationConverter;
    }

    /**
     * Proveedor de contrasenas basado en BCrypt con factor de costo 12.
     *
     * @return codificador de contrasenas
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Descompone la lista de origenes permitidos en valores individuales sin espacios.
     *
     * @return lista inmutable de origenes permitidos
     */
    private List<String> parseAllowedOrigins() {
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .collect(Collectors.toList());
    }
}
