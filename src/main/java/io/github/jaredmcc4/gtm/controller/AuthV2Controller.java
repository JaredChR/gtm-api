package io.github.jaredmcc4.gtm.controller;

import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.dto.auth.RegistroRequest;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.dto.usuario.UsuarioDto;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.mapper.UsuarioMapper;
import io.github.jaredmcc4.gtm.services.AuthService;
import io.github.jaredmcc4.gtm.services.SesionCookieService;
import io.github.jaredmcc4.gtm.services.SesionService;
import io.github.jaredmcc4.gtm.services.TurnstileService;
import io.github.jaredmcc4.gtm.services.UsuarioService;
import io.github.jaredmcc4.gtm.util.JwtExtractorUtil;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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
    private final TurnstileService turnstileService;
    private final UsuarioService usuarioService;
    private final UsuarioMapper usuarioMapper;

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
            HttpServletResponse response) {
        SesionTokens tokens = sesionService.iniciarSesion(request);
        cookieService.escribirCookies(response, tokens.accessToken(), tokens.refreshToken());
        return ResponseEntity.ok(ApiResponse.success("Sesión iniciada", usuarioMapper.toDto(tokens.usuario())));
    }

    @Operation(summary = "Renovar sesión rotando el refresh token")
    @PostMapping("/refresh")
    public ResponseEntity<ApiResponse<UsuarioDto>> refresh(
            @CookieValue(name = SesionCookieService.REFRESH_COOKIE, required = false) String refreshToken,
            HttpServletResponse response) {
        SesionTokens tokens = sesionService.renovarSesion(refreshToken);
        cookieService.escribirCookies(response, tokens.accessToken(), tokens.refreshToken());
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
        return ResponseEntity.ok(ApiResponse.success("Sesión activa", usuarioMapper.toDto(usuarioService.obtenerUsuarioPorId(usuarioId))));
    }

    @Operation(summary = "Obtener token CSRF para escrituras")
    @GetMapping("/csrf")
    public ResponseEntity<ApiResponse<Map<String, String>>> csrf(CsrfToken csrfToken) {
        return ResponseEntity.ok(ApiResponse.success("Token CSRF", Map.of(
                "headerName", csrfToken.getHeaderName(),
                "token", csrfToken.getToken()
        )));
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
