package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.RefreshToken;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.dto.auth.SesionActivaDto;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

/**
 * Emite sesiones v2: access JWT de vida corta y refresh opaco rotativo cuyo
 * hash SHA-256 es lo único persistido. La reutilización de un refresh revocado
 * invalida todas las sesiones activas del usuario.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SesionServiceImpl implements SesionService {

    private static final int REFRESH_BYTES = 32;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UsuarioRepository usuarioRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    @Value("${app.session.refresh-expiration-days:30}")
    private long refreshExpirationDays;

    @Override
    @Transactional
    public SesionTokens iniciarSesion(LoginRequest request) {
        Usuario usuario = usuarioRepository.findByEmailWithRoles(request.getEmail())
                .orElseThrow(() -> new BadCredentialsException("Credenciales inválidas."));

        if (!usuario.isActivo() || !passwordEncoder.matches(request.getPassword(), usuario.getContrasenaHash())) {
            throw new BadCredentialsException("Credenciales inválidas.");
        }

        return emitirSesion(usuario);
    }

    @Override
    @Transactional
    public SesionTokens iniciarSesionParaUsuario(Usuario usuario) {
        return emitirSesion(usuario);
    }

    @Override
    @Transactional
    public SesionTokens renovarSesion(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }

        String hash = hashToken(refreshToken);
        RefreshToken token = refreshTokenRepository.findByToken(hash)
                .orElseThrow(() -> new UnauthorizedException("Sesión no válida o expirada."));

        if (Boolean.TRUE.equals(token.getRevoked())) {
            // Posible robo/reutilización: se invalidan todas las sesiones del usuario.
            refreshTokenRepository.revokeAllActiveByUsuarioId(token.getUsuario().getId());
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }

        if (!token.getExpiresAt().isAfter(LocalDateTime.now(ZoneOffset.UTC)) || !token.getUsuario().isActivo()) {
            token.setRevoked(true);
            refreshTokenRepository.save(token);
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }

        Usuario usuario = usuarioRepository.findByEmailWithRoles(token.getUsuario().getEmail())
                .orElseThrow(() -> new UnauthorizedException("Sesión no válida o expirada."));

        token.setRevoked(true);
        refreshTokenRepository.save(token);
        return emitirSesion(usuario);
    }

    @Override
    @Transactional
    public void cerrarSesion(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.findByToken(hashToken(refreshToken)).ifPresent(token -> {
            if (!Boolean.TRUE.equals(token.getRevoked())) {
                token.setRevoked(true);
                refreshTokenRepository.save(token);
            }
        });
    }

    @Override
    @Transactional
    public void revocarTodasLasSesiones(Long usuarioId) {
        refreshTokenRepository.revokeAllActiveByUsuarioId(usuarioId);
    }

    @Override
    public List<SesionActivaDto> listarSesionesActivas(Long usuarioId, String refreshTokenActual) {
        LocalDateTime ahora = LocalDateTime.now(ZoneOffset.UTC);
        String hashActual = (refreshTokenActual == null || refreshTokenActual.isBlank())
                ? null
                : hashToken(refreshTokenActual);
        return refreshTokenRepository
                .findByUsuarioIdAndRevokedFalseAndExpiresAtAfterOrderByCreatedAtDesc(usuarioId, ahora)
                .stream()
                .map(token -> SesionActivaDto.builder()
                        .id(token.getId())
                        .creadaEn(token.getCreatedAt())
                        .expiraEn(token.getExpiresAt())
                        .actual(hashActual != null && hashActual.equals(token.getToken()))
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public void revocarSesion(Long usuarioId, Long sesionId) {
        RefreshToken token = refreshTokenRepository.findByIdAndUsuarioId(sesionId, usuarioId)
                .filter(activo -> !Boolean.TRUE.equals(activo.getRevoked()))
                .orElseThrow(() -> new ResourceNotFoundException("Sesión no encontrada."));
        token.setRevoked(true);
        refreshTokenRepository.save(token);
    }

    private SesionTokens emitirSesion(Usuario usuario) {
        List<String> roles = usuario.getRoles().stream().map(Rol::getNombreRol).toList();
        String accessToken = jwtUtil.generarToken(usuario.getEmail(), usuario.getId(), roles);
        String refreshToken = generarRefreshToken();
        RefreshToken entidad = RefreshToken.builder()
                .usuario(usuario)
                .token(hashToken(refreshToken))
                .expiresAt(LocalDateTime.now(ZoneOffset.UTC).plusDays(refreshExpirationDays))
                .revoked(false)
                .build();
        refreshTokenRepository.save(entidad);
        return new SesionTokens(accessToken, refreshToken, jwtExpiration, usuario);
    }

    private static String generarRefreshToken() {
        byte[] bytes = new byte[REFRESH_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String rawToken) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
