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
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.Duration;
import java.util.Date;
import java.util.Base64;
import java.util.List;
import java.util.Locale;

/**
 * Emite sesiones v2: access JWT de vida corta y refresh opaco rotativo cuyo
 * hash SHA-256 es lo único persistido. La reutilización de un refresh ya rotado
 * invalida todas las sesiones activas del usuario. Cerrar una sesión borra el
 * suyo: el dispositivo que la tenía recibe 401 sin arrastrar a los demás.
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
    private final RateLimiterService rateLimiterService;
    private final TransactionOperations transacciones;

    private static final long ACCESO_MS = Duration.ofMinutes(15).toMillis();
    private static final int MAX_SESIONES = 10;

    /** Hash de un valor aleatorio desechado, para comparar cuando el correo no existe. */
    private String hashSinCuenta;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    @Value("${app.session.refresh-expiration-days:30}")
    private long refreshExpirationDays;

    @PostConstruct
    void prepararHashSinCuenta() {
        hashSinCuenta = passwordEncoder.encode(generarRefreshToken());
    }

    /**
     * Sin transacción durante BCrypt: unas pocas peticiones simultáneas retendrían
     * todas las conexiones. La contraseña se vuelve a contrastar con la cuenta
     * bloqueada, por si cambió mientras tanto.
     */
    @Override
    @Transactional(propagation = Propagation.SUPPORTS)
    public SesionTokens iniciarSesion(LoginRequest request, boolean dispositivoConocido) {
        rateLimiterService.exigirCupoDeLogin(request.getEmail(), dispositivoConocido);
        // MySQL ignora acentos al comparar: una variante del correo tendría otro cupo.
        Usuario usuario = usuarioRepository.findByEmailWithRoles(request.getEmail())
                .filter(u -> mismoCorreo(u.getEmail(), request.getEmail())).orElseGet(() -> {
            // Mismo trabajo que con una cuenta real: el tiempo no delata si existe.
            passwordEncoder.matches(request.getPassword(), hashSinCuenta);
            throw new BadCredentialsException("Credenciales inválidas.");
        });

        if (!usuario.isActivo() || !passwordEncoder.matches(request.getPassword(), usuario.getContrasenaHash())) {
            throw new BadCredentialsException("Credenciales inválidas.");
        }

        return transacciones.execute(tx -> {
            Usuario titular = bloquearUsuario(usuario.getId());
            if (!titular.getContrasenaHash().equals(usuario.getContrasenaHash())) {
                throw new BadCredentialsException("Credenciales inválidas.");
            }
            return nuevaSesion(titular);
        });
    }

    /** Igual que la clave del cupo de acceso: una variante que solo iguale una de las dos lo evadiría. */
    private static boolean mismoCorreo(String guardado, String recibido) {
        return guardado.toLowerCase(Locale.ROOT).equals(recibido.toLowerCase(Locale.ROOT));
    }

    @Override
    @Transactional
    public SesionTokens iniciarSesionParaUsuario(Usuario usuario) {
        return nuevaSesion(bloquearUsuario(usuario.getId()));
    }

    private SesionTokens nuevaSesion(Usuario titular) {
        LocalDateTime ahora = TiempoUtc.ahora();
        refreshTokenRepository.deleteAll(refreshTokenRepository.bloquearSesionesWeb(titular.getId(), ahora).stream()
                .skip(MAX_SESIONES - 1L).toList());
        return emitirSesion(titular, ahora, ahora);
    }

    private Usuario bloquearUsuario(Long id) {
        return usuarioRepository.bloquearParaSesion(id).filter(Usuario::isActivo)
                .orElseThrow(SesionServiceImpl::sesionInvalida);
    }

    private static UnauthorizedException sesionInvalida() {
        return new UnauthorizedException("Sesión no válida o expirada.");
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public SesionTokens renovarSesion(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }

        String hash = hashToken(refreshToken);
        Long id = refreshTokenRepository.propietario(hash).orElseThrow(SesionServiceImpl::sesionInvalida);
        Usuario usuario = bloquearUsuario(id);
        RefreshToken token = refreshTokenRepository.findForUpdateByToken(hash)
                .orElseThrow(SesionServiceImpl::sesionInvalida);
        LocalDateTime ahora = TiempoUtc.ahora();
        if (!token.getExpiresAt().isAfter(ahora)) {
            throw sesionInvalida();
        }

        if (Boolean.TRUE.equals(token.getRevoked())) {
            // Posible robo/reutilización: se invalidan todas las sesiones del usuario.
            refreshTokenRepository.eliminarActivasPorUsuarioId(token.getUsuario().getId());
            throw new UnauthorizedException("Sesión no válida o expirada.");
        }

        token.setRevoked(true);
        return emitirSesion(usuario, inicio(token), ahora);
    }

    @Override
    @Transactional
    public void cerrarSesion(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        refreshTokenRepository.eliminarActivaPorToken(hashToken(refreshToken));
    }

    @Override
    @Transactional
    public void revocarTodasLasSesiones(Long usuarioId) {
        bloquearUsuario(usuarioId);
        refreshTokenRepository.eliminarActivasPorUsuarioId(usuarioId);
    }

    @Override
    @Transactional
    public boolean esSesionActiva(Long usuarioId, String refreshToken) {
        return refreshToken != null && refreshTokenRepository.findForUpdateByToken(hashToken(refreshToken))
                .filter(token -> usuarioId.equals(token.getUsuario().getId()))
                .filter(token -> !Boolean.TRUE.equals(token.getRevoked()))
                .filter(token -> token.getExpiresAt().isAfter(TiempoUtc.ahora()))
                .isPresent();
    }

    @Override
    public List<SesionActivaDto> listarSesionesActivas(Long usuarioId, String refreshTokenActual) {
        LocalDateTime ahora = TiempoUtc.ahora();
        String hashActual = (refreshTokenActual == null || refreshTokenActual.isBlank())
                ? null
                : hashToken(refreshTokenActual);
        return refreshTokenRepository
                .findByUsuarioIdAndRevokedFalseAndExpiresAtAfterOrderByCreatedAtDesc(usuarioId, ahora)
                .stream()
                .map(token -> SesionActivaDto.builder()
                        .id(token.getId())
                        .creadaEn(inicio(token))
                        .expiraEn(token.getExpiresAt())
                        .actual(hashActual != null && hashActual.equals(token.getToken()))
                        .build())
                .toList();
    }

    @Override
    @Transactional
    public void revocarSesion(Long usuarioId, Long sesionId) {
        // Espera a una renovación en curso: borrar el token recién rotado dejaría vivo al nuevo.
        bloquearUsuario(usuarioId);
        RefreshToken token = refreshTokenRepository.findByIdAndUsuarioId(sesionId, usuarioId)
                .filter(activo -> !Boolean.TRUE.equals(activo.getRevoked()))
                .orElseThrow(() -> new ResourceNotFoundException("Sesión no encontrada."));
        refreshTokenRepository.delete(token);
    }

    private static LocalDateTime inicio(RefreshToken token) {
        return token.getSessionStartedAt() == null ? token.getCreatedAt() : token.getSessionStartedAt();
    }

    private SesionTokens emitirSesion(Usuario usuario, LocalDateTime inicio, LocalDateTime ahora) {
        LocalDateTime limite = inicio.plusDays(Math.min(30, refreshExpirationDays));
        LocalDateTime inactividad = ahora.plusDays(14);
        LocalDateTime vence = limite.isBefore(inactividad) ? limite : inactividad;
        Duration ttl = Duration.between(TiempoUtc.aInstant(ahora), TiempoUtc.aInstant(vence));
        if (ttl.toSeconds() < 1) {
            throw sesionInvalida();
        }
        long acceso = Math.min(jwtExpiration, Math.min(ACCESO_MS, ttl.toMillis()));
        List<String> roles = usuario.getRoles().stream().map(Rol::getNombreRol).toList();
        String accessToken = jwtUtil.generarToken(usuario.getEmail(), usuario.getId(), roles,
                Date.from(TiempoUtc.aInstant(ahora).plusMillis(acceso)));
        String refreshToken = generarRefreshToken();
        RefreshToken entidad = RefreshToken.builder()
                .usuario(usuario)
                .token(hashToken(refreshToken))
                .sessionStartedAt(inicio)
                .expiresAt(vence)
                .revoked(false)
                .build();
        refreshTokenRepository.save(entidad);
        return new SesionTokens(accessToken, refreshToken, acceso, ttl, usuario);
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
