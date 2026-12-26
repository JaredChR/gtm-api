package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.config.OAuthProviderProperties;
import io.github.jaredmcc4.gtm.domain.EstadoOAuth;
import io.github.jaredmcc4.gtm.domain.IdentidadOAuth;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.OAuthUserInfo;
import io.github.jaredmcc4.gtm.dto.auth.SesionTokens;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.DuplicateResourceException;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.IdentidadOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.util.StringUtils;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

/**
 * Implementación del flujo OAuth v2. No confía en redirect URI ni en estado
 * enviados por el cliente: todo se genera y persiste en el servidor.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OAuthAuthorizationServiceImpl implements OAuthAuthorizationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int STATE_BYTES = 32;
    private static final int BINDING_BYTES = 32;
    private static final int VERIFIER_BYTES = 48;
    private static final String GOOGLE_AUTHORIZE_URL = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String GITHUB_AUTHORIZE_URL = "https://github.com/login/oauth/authorize";

    private final OAuthProviderProperties oauthProperties;
    private final OAuthProviderClient providerClient;
    private final EstadoOAuthRepository estadoRepository;
    private final IdentidadOAuthRepository identidadRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionOperations transacciones;
    private final SesionService sesiones;

    @Value("${app.oauth.state-expiration-minutes:10}")
    private long stateExpirationMinutes;

    @Override
    @Transactional
    public OAuthStartResult iniciar(OAuthProvider provider, Long linkUsuarioId) {
        OAuthProviderProperties.Provider cfg = validarConfiguracion(provider);
        if (linkUsuarioId != null && !usuarioRepository.existsById(linkUsuarioId)) {
            throw new ResourceNotFoundException("Usuario no encontrado.");
        }
        if (stateExpirationMinutes < 1 || stateExpirationMinutes > 30) {
            throw new IllegalArgumentException("La expiración del estado OAuth está fuera de rango.");
        }

        LocalDateTime ahora = TiempoUtc.ahora();

        String state = aleatorioBase64Url(STATE_BYTES);
        String binding = aleatorioBase64Url(BINDING_BYTES);
        String codeVerifier = aleatorioBase64Url(VERIFIER_BYTES);
        LocalDateTime expira = ahora.plusMinutes(stateExpirationMinutes);

        EstadoOAuth estado = EstadoOAuth.builder()
                .stateHash(sha256Hex(state))
                .provider(provider)
                .codeVerifier(codeVerifier)
                .redirectUri(cfg.getRedirectUri())
                .browserBindingHash(sha256Hex(binding))
                .linkUsuarioId(linkUsuarioId)
                .expiresAt(expira)
                .build();
        estadoRepository.save(estado);

        String authorizationUrl = construirAuthorizationUrl(provider, cfg, state, codeVerifier);
        log.info("Flujo OAuth iniciado para proveedor {} (vinculación: {})",
                provider, linkUsuarioId != null);
        return new OAuthStartResult(authorizationUrl, binding, stateExpirationMinutes * 60);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OAuthProvider> proveedoresVinculados(Long usuarioId) {
        return identidadRepository.findByUsuarioId(usuarioId).stream()
                .map(IdentidadOAuth::getProvider)
                .sorted()
                .toList();
    }

    @Override
    @Transactional
    public void desvincular(Long usuarioId, OAuthProvider provider) {
        bloquearCuenta(usuarioId);
        IdentidadOAuth identidad = identidadRepository.findByUsuarioIdAndProvider(usuarioId, provider)
                .orElseThrow(() -> new ResourceNotFoundException("El proveedor no está vinculado a la cuenta."));
        identidadRepository.delete(identidad);
        log.info("Identidad OAuth {} desvinculada de usuario ID: {}", provider, usuarioId);
    }

    /**
     * Consume el estado y resuelve la cuenta en transacciones separadas: entre
     * ambas se llama al proveedor, que no debe retener una conexión a la base.
     * El estado queda consumido aunque el proveedor falle.
     */
    @Override
    public SesionTokens completar(
            OAuthProvider provider,
            String code,
            String state,
            String bindingCookie,
            Long usuarioAutenticadoId,
            String refreshToken) {
        if (!StringUtils.hasText(code) || !StringUtils.hasText(state) || !StringUtils.hasText(bindingCookie)) {
            throw new UnauthorizedException(CodigoError.OAUTH_STATE_INVALID, "Estado OAuth inválido o expirado.");
        }
        EstadoOAuth estado = transacciones.execute(
                tx -> consumirEstado(provider, state, bindingCookie, usuarioAutenticadoId, refreshToken));
        OAuthUserInfo info = providerClient.intercambiarYObtenInfo(provider, validarConfiguracion(provider),
                code, estado.getRedirectUri(), estado.getCodeVerifier());

        Long linkUsuarioId = estado.getLinkUsuarioId();
        // El cierre o la recuperación pueden ocurrir mientras responde el proveedor.
        // Confirmar el vínculo y sustituir la sesión en la misma transacción.
        return transacciones.execute(tx -> {
            Usuario usuario = linkUsuarioId != null
                    ? vincularIdentidad(linkUsuarioId, provider, info, refreshToken)
                    : resolverLogin(provider, info);
            sesiones.cerrarSesion(refreshToken);
            return sesiones.iniciarSesionParaUsuario(usuario);
        });
    }

    private EstadoOAuth consumirEstado(
            OAuthProvider provider, String state, String bindingCookie, Long usuarioAutenticadoId, String refreshToken) {
        LocalDateTime ahora = TiempoUtc.ahora();
        EstadoOAuth estado = estadoRepository.findByStateHash(sha256Hex(state))
                .orElseThrow(() -> new UnauthorizedException(CodigoError.OAUTH_STATE_INVALID, "Estado OAuth inválido o expirado."));

        if (estado.getUsedAt() != null
                || !estado.getExpiresAt().isAfter(ahora)
                || estado.getProvider() != provider
                || !hashesIguales(estado.getBrowserBindingHash(), sha256Hex(bindingCookie))) {
            throw new UnauthorizedException(CodigoError.OAUTH_STATE_INVALID, "Estado OAuth inválido o expirado.");
        }

        Long linkUsuarioId = estado.getLinkUsuarioId();
        if (linkUsuarioId != null
                && (!linkUsuarioId.equals(usuarioAutenticadoId) || !sesiones.esSesionActiva(linkUsuarioId, refreshToken))) {
            throw new UnauthorizedException("Se requiere la sesión que inició la vinculación OAuth.");
        }

        if (estadoRepository.marcarUsado(estado.getId(), ahora) != 1) {
            throw new UnauthorizedException(CodigoError.OAUTH_STATE_INVALID, "Estado OAuth inválido o expirado.");
        }

        return estado;
    }

    private Usuario resolverLogin(OAuthProvider provider, OAuthUserInfo info) {
        IdentidadOAuth identidad = identidadRepository
                .findByProviderAndProviderSubject(provider, info.providerId())
                .orElse(null);
        if (identidad != null) {
            Usuario usuario = identidad.getUsuario();
            if (usuario == null || !usuario.isActivo()) {
                throw new UnauthorizedException("El usuario está desactivado.");
            }
            Usuario titular = bloquearCuenta(usuario.getId());
            if (identidadRepository.findForUpdateByIdAndUsuarioId(identidad.getId(), titular.getId()).isEmpty()) {
                throw new UnauthorizedException("El proveedor ya no está vinculado.");
            }
            return titular;
        }

        String email = info.email().trim().toLowerCase(Locale.ROOT);
        if (usuarioRepository.findByEmail(email).isPresent()) {
            throw new DuplicateResourceException(CodigoError.OAUTH_EMAIL_ACCOUNT_EXISTS,
                    "Ya existe una cuenta con ese correo. Inicia sesión con contraseña y vincula el proveedor desde tu perfil.");
        }
        if (email.length() > 190) {
            throw new IllegalArgumentException("El correo del proveedor excede la longitud permitida.");
        }

        Rol rolUser = rolRepository.findByNombreRol("USER")
                .orElseThrow(() -> new ResourceNotFoundException("El rol de usuario no existe."));
        String nombre = objetosATexto(info.displayName());
        if (!StringUtils.hasText(nombre)) {
            nombre = email;
        }
        if (nombre.length() > 120) {
            nombre = nombre.substring(0, 120);
        }
        Usuario usuario = Usuario.builder()
                .email(email)
                .contrasenaHash(passwordEncoder.encode(
                        "oauth-" + provider.name().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID()))
                .nombreUsuario(nombre)
                .activo(true)
                .roles(new HashSet<>(List.of(rolUser)))
                .build();
        Usuario guardado = usuarioRepository.save(usuario);
        identidadRepository.save(IdentidadOAuth.builder()
                .usuario(guardado)
                .provider(provider)
                .providerSubject(info.providerId())
                .build());
        log.info("Cuenta creada mediante OAuth {} para usuario ID: {}", provider, guardado.getId());
        return guardado;
    }

    private Usuario bloquearCuenta(Long usuarioId) {
        return usuarioRepository.bloquearParaSesion(usuarioId).filter(Usuario::isActivo)
                .orElseThrow(() -> new UnauthorizedException("Usuario de la sesión no encontrado."));
    }

    private Usuario vincularIdentidad(Long linkUsuarioId, OAuthProvider provider, OAuthUserInfo info, String refreshToken) {
        Usuario objetivo = bloquearCuenta(linkUsuarioId);
        if (!sesiones.esSesionActiva(linkUsuarioId, refreshToken)) {
            throw new UnauthorizedException("Se requiere la sesión que inició la vinculación OAuth.");
        }

        IdentidadOAuth existente = identidadRepository
                .findByProviderAndProviderSubject(provider, info.providerId())
                .orElse(null);
        if (existente != null) {
            if (existente.getUsuario() != null && linkUsuarioId.equals(existente.getUsuario().getId())) {
                return objetivo;
            }
            throw new DuplicateResourceException(CodigoError.OAUTH_IDENTITY_CONFLICT, "La identidad OAuth ya está vinculada a otra cuenta.");
        }
        if (identidadRepository.findByUsuarioIdAndProvider(linkUsuarioId, provider).isPresent()) {
            throw new DuplicateResourceException(CodigoError.OAUTH_IDENTITY_CONFLICT, "La cuenta ya tiene un vínculo con este proveedor OAuth.");
        }

        identidadRepository.save(IdentidadOAuth.builder()
                .usuario(objetivo)
                .provider(provider)
                .providerSubject(info.providerId())
                .build());
        log.info("Identidad OAuth vinculada a usuario ID: {}", linkUsuarioId);
        return objetivo;
    }

    private OAuthProviderProperties.Provider validarConfiguracion(OAuthProvider provider) {
        OAuthProviderProperties.Provider cfg = oauthProperties.getProvider(provider);
        if (cfg == null
                || !StringUtils.hasText(cfg.getClientId())
                || !StringUtils.hasText(cfg.getClientSecret())
                || !StringUtils.hasText(cfg.getRedirectUri())
                || !StringUtils.hasText(cfg.getTokenUri())
                || !StringUtils.hasText(cfg.getUserInfoUri())) {
            throw new IllegalArgumentException("El proveedor OAuth no está configurado.");
        }
        if (provider == OAuthProvider.GITHUB && !StringUtils.hasText(cfg.getEmailsUri())) {
            throw new IllegalArgumentException("El proveedor OAuth no está configurado.");
        }
        return cfg;
    }

    private String construirAuthorizationUrl(
            OAuthProvider provider,
            OAuthProviderProperties.Provider cfg,
            String state,
            String codeVerifier) {
        String base = provider == OAuthProvider.GOOGLE ? GOOGLE_AUTHORIZE_URL : GITHUB_AUTHORIZE_URL;
        String scope = provider == OAuthProvider.GOOGLE
                ? "openid email profile"
                : "read:user user:email";
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(base)
                .queryParam("client_id", cfg.getClientId())
                .queryParam("redirect_uri", cfg.getRedirectUri())
                .queryParam("response_type", "code")
                .queryParam("scope", scope)
                .queryParam("state", state)
                .queryParam("code_challenge", pkceChallenge(codeVerifier))
                .queryParam("code_challenge_method", "S256");
        if (provider == OAuthProvider.GOOGLE) {
            builder.queryParam("access_type", "online").queryParam("prompt", "consent");
        } else {
            builder.queryParam("allow_signup", "true");
        }
        return builder.build().encode(StandardCharsets.UTF_8).toUriString();
    }

    private static String aleatorioBase64Url(int bytes) {
        byte[] valor = new byte[bytes];
        SECURE_RANDOM.nextBytes(valor);
        return java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(valor);
    }

    private static String pkceChallenge(String codeVerifier) {
        return java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(sha256Bytes(codeVerifier));
    }

    private static String sha256Hex(String valor) {
        return java.util.HexFormat.of().formatHex(sha256Bytes(valor));
    }

    private static byte[] sha256Bytes(String valor) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(valor.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }

    private static boolean hashesIguales(String esperado, String recibido) {
        return MessageDigest.isEqual(
                esperado.getBytes(StandardCharsets.UTF_8),
                recibido.getBytes(StandardCharsets.UTF_8));
    }

    private static String objetosATexto(Object valor) {
        return valor == null ? "" : Objects.toString(valor, "").trim();
    }
}
