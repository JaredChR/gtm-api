package io.github.jaredmcc4.gtm.controller;

import io.github.jaredmcc4.gtm.dto.auth.EliminarCuentaRequest;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.dto.auth.OAuthCallbackRequest;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.OAuthStartResponse;
import io.github.jaredmcc4.gtm.dto.auth.RegistroRequest;
import io.github.jaredmcc4.gtm.dto.auth.RestablecerPasswordRequest;
import io.github.jaredmcc4.gtm.dto.auth.SesionActivaDto;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;
import io.github.jaredmcc4.gtm.dto.auth.SolicitudRecuperacionRequest;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.dto.usuario.UsuarioDto;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.mapper.UsuarioMapper;
import io.github.jaredmcc4.gtm.services.AuthService;
import io.github.jaredmcc4.gtm.services.CuentaService;
import io.github.jaredmcc4.gtm.services.DispositivoConocidoService;
import io.github.jaredmcc4.gtm.services.OAuthAuthorizationService;
import io.github.jaredmcc4.gtm.services.OAuthStartResult;
import io.github.jaredmcc4.gtm.services.RecoveryService;
import io.github.jaredmcc4.gtm.services.SesionCookieService;
import io.github.jaredmcc4.gtm.services.SesionService;
import io.github.jaredmcc4.gtm.services.TurnstileService;
import io.github.jaredmcc4.gtm.services.UsuarioService;
import io.github.jaredmcc4.gtm.util.JwtExtractorUtil;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * API web v2: la sesión se transporta en cookies HttpOnly y se protege con CSRF.
 * Los tokens nunca se incluyen en el cuerpo JSON.
 */
@RestController
@RequestMapping("/api/v2/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticación v2", description = "Sesión web con cookies HttpOnly y protección CSRF")
public class AuthV2Controller {

    private final AuthService authService;
    private final SesionService sesionService;
    private final SesionCookieService cookieService;
    private final DispositivoConocidoService dispositivoConocidoService;
    private final TurnstileService turnstileService;
    private final UsuarioService usuarioService;
    private final UsuarioMapper usuarioMapper;
    private final RecoveryService recoveryService;
    private final CuentaService cuentaService;
    private final OAuthAuthorizationService oauthAuthorizationService;

    @Operation(summary = "Registrar usuario")
    @PostMapping("/registro")
    public ResponseEntity<ApiResponse<UsuarioDto>> registrar(
            @Valid @RequestBody RegistroRequest request,
            HttpServletRequest httpRequest) {
        turnstileService.verificarToken(request.getTurnstileToken(), clientIp(httpRequest));
        var usuario = authService.registrarUsuario(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Usuario registrado exitosamente", usuarioMapper.toDto(usuario)));
    }

    @Operation(summary = "Iniciar sesión y crear cookies HttpOnly")
    @PostMapping("/login")
    public ResponseEntity<ApiResponse<UsuarioDto>> login(
            @Valid @RequestBody LoginRequest request,
            @Parameter(hidden = true)
            @CookieValue(name = SesionCookieService.DEVICE_COOKIE, required = false) String dispositivo,
            HttpServletResponse response) {
        SesionTokens tokens = sesionService.iniciarSesion(request,
                dispositivoConocidoService.reconoce(request.getEmail(), dispositivo));
        cookieService.escribirCookies(response, tokens);
        return ResponseEntity.ok(ApiResponse.success("Sesión iniciada", usuarioMapper.toDto(tokens.usuario())));
    }

    @Operation(summary = "Iniciar flujo OAuth con state y PKCE gestionados por el servidor")
    @GetMapping("/oauth/{provider}/start")
    public ResponseEntity<ApiResponse<OAuthStartResponse>> oauthStart(
            @PathVariable String provider,
            HttpServletResponse response) {
        OAuthProvider providerEnum = parseProvider(provider);
        OAuthStartResult inicio = oauthAuthorizationService.iniciar(providerEnum, null);
        cookieService.escribirCookieOAuth(response, inicio.bindingValue(),
                Duration.ofSeconds(inicio.expiresInSeconds()));
        return ResponseEntity.ok(ApiResponse.success("Flujo OAuth iniciado",
                OAuthStartResponse.builder()
                        .provider(providerEnum.name().toLowerCase(Locale.ROOT))
                        .authorizationUrl(inicio.authorizationUrl())
                        .build()));
    }

    @Operation(summary = "Iniciar vinculación OAuth para la cuenta autenticada")
    @PostMapping("/oauth/{provider}/link/start")
    public ResponseEntity<ApiResponse<OAuthStartResponse>> oauthLinkStart(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String provider,
            HttpServletResponse response) {
        Long usuarioId = requireUsuarioId(jwt);
        OAuthProvider providerEnum = parseProvider(provider);
        OAuthStartResult inicio = oauthAuthorizationService.iniciar(providerEnum, usuarioId);
        cookieService.escribirCookieOAuth(response, inicio.bindingValue(),
                Duration.ofSeconds(inicio.expiresInSeconds()));
        return ResponseEntity.ok(ApiResponse.success("Vinculación OAuth iniciada",
                OAuthStartResponse.builder()
                        .provider(providerEnum.name().toLowerCase(Locale.ROOT))
                        .authorizationUrl(inicio.authorizationUrl())
                        .build()));
    }

    @Operation(summary = "Listar los proveedores OAuth vinculados a la cuenta autenticada")
    @GetMapping("/identidades")
    public ResponseEntity<ApiResponse<List<OAuthProvider>>> identidades(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(ApiResponse.success("Proveedores vinculados",
                oauthAuthorizationService.proveedoresVinculados(requireUsuarioId(jwt))));
    }

    @Operation(summary = "Desvincular un proveedor OAuth de la cuenta autenticada")
    @DeleteMapping("/identidades/{provider}")
    public ResponseEntity<ApiResponse<Void>> desvincularIdentidad(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String provider) {
        oauthAuthorizationService.desvincular(requireUsuarioId(jwt), parseProvider(provider));
        return ResponseEntity.ok(ApiResponse.success("Proveedor desvinculado", null));
    }

    @Operation(summary = "Completar callback OAuth con state y PKCE")
    @PostMapping("/oauth/{provider}/callback")
    public ResponseEntity<ApiResponse<UsuarioDto>> oauthCallback(
            @PathVariable String provider,
            @Valid @RequestBody OAuthCallbackRequest request,
            @CookieValue(name = SesionCookieService.OAUTH_STATE_COOKIE, required = false) String bindingCookie,
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            @AuthenticationPrincipal Jwt jwt,
            HttpServletResponse response) {
        OAuthProvider providerEnum = parseProvider(provider);
        Long usuarioJwt = jwt != null ? JwtExtractorUtil.extractUsuarioId(jwt) : null;
        try {
            SesionTokens tokens = oauthAuthorizationService.completar(
                    providerEnum, request.getCode(), request.getState(), bindingCookie, usuarioJwt, refreshToken);
            cookieService.escribirCookies(response, tokens);
            return ResponseEntity.ok(ApiResponse.success("Sesión iniciada", usuarioMapper.toDto(tokens.usuario())));
        } finally {
            cookieService.limpiarCookieOAuth(response);
        }
    }

    private OAuthProvider parseProvider(String provider) {
        try {
            return OAuthProvider.valueOf(provider.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Proveedor OAuth no soportado.");
        }
    }

    @Operation(summary = "Renovar sesión rotando el refresh token")
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<UsuarioDto>> refresh(
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        SesionTokens tokens = sesionService.renovarSesion(refreshToken);
        cookieService.escribirCookies(response, tokens);
        return ResponseEntity.ok(ApiResponse.success("Sesión renovada", usuarioMapper.toDto(tokens.usuario())));
    }

    @Operation(summary = "Cerrar sesión y revocar el refresh token")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        sesionService.cerrarSesion(refreshToken);
        cookieService.limpiarCookies(response);
        return ResponseEntity.ok(ApiResponse.success("Sesión cerrada", null));
    }

    @Operation(summary = "Obtener la sesión actual")
    @GetMapping("/sesion")
    public ResponseEntity<ApiResponse<UsuarioDto>> sesion(@AuthenticationPrincipal Jwt jwt) {
        if (jwt == null) {
            throw new UnauthorizedException("Sesión requerida.");
        }
        Long usuarioId = JwtExtractorUtil.extractUsuarioId(jwt);
        try {
            return ResponseEntity.ok(ApiResponse.success("Sesión activa", usuarioMapper.toDto(usuarioService.obtenerUsuarioPorId(usuarioId))));
        } catch (ResourceNotFoundException e) {
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }
    }

    @Operation(summary = "Listar sesiones activas del usuario")
    @GetMapping("/sesiones")
    public ResponseEntity<ApiResponse<List<SesionActivaDto>>> sesiones(
            @AuthenticationPrincipal Jwt jwt,
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken) {
        Long usuarioId = requireUsuarioId(jwt);
        return ResponseEntity.ok(ApiResponse.success(
                "Sesiones activas",
                sesionService.listarSesionesActivas(usuarioId, refreshToken)));
    }

    @Operation(summary = "Revocar todas las sesiones activas")
    @DeleteMapping("/sesiones")
    public ResponseEntity<ApiResponse<Void>> revocarTodasLasSesiones(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletResponse response) {
        Long usuarioId = requireUsuarioId(jwt);
        sesionService.revocarTodasLasSesiones(usuarioId);
        cookieService.limpiarCookies(response);
        return ResponseEntity.ok(ApiResponse.success("Sesiones revocadas", null));
    }

    @Operation(summary = "Revocar una sesión propia")
    @DeleteMapping("/sesiones/{id}")
    public ResponseEntity<ApiResponse<Void>> revocarSesion(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        Long usuarioId = requireUsuarioId(jwt);
        boolean esActual = sesionService.listarSesionesActivas(usuarioId, refreshToken)
                .stream()
                .anyMatch(sesion -> id.equals(sesion.getId()) && sesion.isActual());
        sesionService.revocarSesion(usuarioId, id);
        if (esActual) {
            cookieService.limpiarCookies(response);
        }
        return ResponseEntity.ok(ApiResponse.success("Sesión revocada", null));
    }

    @Operation(summary = "Solicitar recuperación de contraseña")
    @PostMapping("/recuperacion")
    public ResponseEntity<ApiResponse<Void>> recuperacion(@Valid @RequestBody SolicitudRecuperacionRequest request) {
        recoveryService.solicitarRecuperacion(request.getEmail());
        return ResponseEntity.ok(ApiResponse.success(
                "Si el correo está registrado, recibirás instrucciones de recuperación.", null));
    }

    @Operation(summary = "Restablecer contraseña con token de un solo uso")
    @PostMapping("/restablecer")
    public ResponseEntity<ApiResponse<Void>> restablecer(
            @Valid @RequestBody RestablecerPasswordRequest request,
            HttpServletResponse response) {
        String email = recoveryService.restablecerPassword(request.getToken(), request.getNuevaPassword());
        // Quien controla el buzón es el titular: puede entrar aunque el cupo esté agotado.
        cookieService.escribirCookieDispositivo(response, email);
        return ResponseEntity.ok(ApiResponse.success("Contraseña restablecida", null));
    }

    @Operation(summary = "Eliminar la cuenta autenticada")
    @PostMapping("/cuenta/eliminar")
    public ResponseEntity<ApiResponse<Void>> eliminarCuenta(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody EliminarCuentaRequest request,
            HttpServletResponse response) {
        if (jwt == null) {
            throw new UnauthorizedException("Sesión requerida.");
        }
        Long usuarioId = JwtExtractorUtil.extractUsuarioId(jwt);
        cuentaService.eliminarCuenta(usuarioId, request.getPasswordActual());
        cookieService.limpiarCookies(response);
        cookieService.limpiarCookieDispositivo(response);
        return ResponseEntity.ok(ApiResponse.success("Cuenta eliminada", null));
    }

    @Operation(summary = "Obtener token CSRF para escrituras")
    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<Map<String, String>>> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok(ApiResponse.success("Token CSRF", Map.of(
                "headerName", csrfToken.getHeaderName(),
                "token", csrfToken.getToken()
        )));
    }

    private Long requireUsuarioId(Jwt jwt) {
        if (jwt == null) {
            throw new UnauthorizedException("Sesión requerida.");
        }
        return JwtExtractorUtil.extractUsuarioId(jwt);
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
