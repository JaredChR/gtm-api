package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.config.OAuthProviderProperties;
import io.github.jaredmcc4.gtm.domain.EstadoOAuth;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.IdentidadOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("OAuthAuthorizationServiceImpl - state, PKCE y rechazo de flujos inválidos")
class OAuthAuthorizationServiceImplTest {

    @Mock private OAuthProviderClient providerClient;
    @Mock private EstadoOAuthRepository estadoRepository;
    @Mock private IdentidadOAuthRepository identidadRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private RolRepository rolRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private SesionService sesiones;

    private OAuthAuthorizationServiceImpl service;
    private OAuthProviderProperties oauthProperties;

    @BeforeEach
    void setUp() {
        oauthProperties = new OAuthProviderProperties();
        var google = new OAuthProviderProperties.Provider();
        google.setClientId("google-id");
        google.setClientSecret("google-secret");
        google.setRedirectUri("http://localhost:3000/auth/callback/google");
        google.setTokenUri("http://provider.test/token");
        google.setUserInfoUri("http://provider.test/userinfo");
        oauthProperties.setGoogle(google);

        service = new OAuthAuthorizationServiceImpl(
                oauthProperties, providerClient, estadoRepository,
                identidadRepository, usuarioRepository, rolRepository, passwordEncoder,
                org.springframework.transaction.support.TransactionOperations.withoutTransaction(), sesiones);
        ReflectionTestUtils.setField(service, "stateExpirationMinutes", 10L);
    }

    private Map<String, String> queryParams(String url) {
        Map<String, String> params = new HashMap<>();
        for (String pair : URI.create(url).getRawQuery().split("&")) {
            String[] parts = pair.split("=", 2);
            params.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return params;
    }

    private String sha256Hex(String value) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
    }

    private EstadoOAuth estado(String rawState, String binding, OAuthProvider provider,
                               LocalDateTime expiresAt, LocalDateTime usedAt, Long linkUsuarioId) throws Exception {
        return EstadoOAuth.builder()
                .id(1L)
                .stateHash(sha256Hex(rawState))
                .provider(provider)
                .codeVerifier("verifier-123")
                .redirectUri("http://localhost:3000/auth/callback/google")
                .browserBindingHash(sha256Hex(binding))
                .linkUsuarioId(linkUsuarioId)
                .expiresAt(expiresAt)
                .usedAt(usedAt)
                .build();
    }

    @Test
    @DisplayName("inicia guardando hashes de state/binding y URL con PKCE S256")
    void deberiaIniciarConPkceYStateHasheado() throws Exception {
        when(estadoRepository.save(any(EstadoOAuth.class))).thenAnswer(inv -> inv.getArgument(0));

        OAuthStartResult result = service.iniciar(OAuthProvider.GOOGLE, null);

        ArgumentCaptor<EstadoOAuth> captor = ArgumentCaptor.forClass(EstadoOAuth.class);
        verify(estadoRepository).save(captor.capture());
        EstadoOAuth guardado = captor.getValue();
        Map<String, String> params = queryParams(result.authorizationUrl());

        assertThat(params.get("code_challenge_method")).isEqualTo("S256");
        assertThat(params.get("state")).isNotBlank();
        assertThat(guardado.getStateHash()).isEqualTo(sha256Hex(params.get("state")));
        assertThat(guardado.getStateHash()).isNotEqualTo(params.get("state"));
        assertThat(guardado.getBrowserBindingHash()).isEqualTo(sha256Hex(result.bindingValue()));
        assertThat(guardado.getCodeVerifier()).hasSizeGreaterThanOrEqualTo(43);
        String challenge = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256")
                        .digest(guardado.getCodeVerifier().getBytes(StandardCharsets.UTF_8)));
        assertThat(params.get("code_challenge")).isEqualTo(challenge);
        assertThat(guardado.getExpiresAt()).isAfter(LocalDateTime.now(ZoneOffset.UTC));
        assertThat(result.expiresInSeconds()).isEqualTo(600);
    }

    @Test
    @DisplayName("rechaza proveedor sin configuración y estado expirado/usado/ajeno")
    void deberiaRechazarEstadosInvalidos() throws Exception {
        assertThatThrownBy(() -> service.iniciar(OAuthProvider.GITHUB, null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("configurado");

        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5);
        LocalDateTime pasado = LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1);

        when(estadoRepository.findByStateHash(sha256Hex("state-1")))
                .thenReturn(Optional.of(estado("state-1", "bind-1", OAuthProvider.GOOGLE, pasado, null, null)));
        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-1", "bind-1", null, null))
                .isInstanceOf(UnauthorizedException.class);

        when(estadoRepository.findByStateHash(sha256Hex("state-2")))
                .thenReturn(Optional.of(estado("state-2", "bind-1", OAuthProvider.GOOGLE, futuro, null, null)));
        // Provider distinto
        assertThatThrownBy(() -> service.completar(OAuthProvider.GITHUB, "code", "state-2", "bind-1", null, null))
                .isInstanceOf(UnauthorizedException.class);
        // Binding incorrecto
        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-2", "otro-bind", null, null))
                .isInstanceOf(UnauthorizedException.class);
        // Sin cookie
        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-2", "", null, null))
                .isInstanceOf(UnauthorizedException.class);

        when(estadoRepository.findByStateHash(sha256Hex("state-3")))
                .thenReturn(Optional.of(estado("state-3", "bind-3", OAuthProvider.GOOGLE,
                        futuro, LocalDateTime.now(ZoneOffset.UTC), null)));
        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-3", "bind-3", null, null))
                .isInstanceOf(UnauthorizedException.class);

        verify(providerClient, never()).intercambiarYObtenInfo(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("un state de vinculación exige la misma sesión autenticada")
    void deberiaExigirSesionParaVinculacion() throws Exception {
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5);
        when(estadoRepository.findByStateHash(sha256Hex("state-link")))
                .thenReturn(Optional.of(estado("state-link", "bind-1", OAuthProvider.GOOGLE, futuro, null, 7L)));

        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-link", "bind-1", null, null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("sesión");
        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-link", "bind-1", 8L, null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("sesión");
        verify(estadoRepository, never()).marcarUsado(anyLong(), any());
    }

    @Test
    @DisplayName("rechaza reutilización atómica si el estado ya fue consumido en paralelo")
    void deberiaRechazarConsumoConcurrente() throws Exception {
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5);
        when(estadoRepository.findByStateHash(sha256Hex("state-race")))
                .thenReturn(Optional.of(estado("state-race", "bind-1", OAuthProvider.GOOGLE, futuro, null, null)));
        when(estadoRepository.marcarUsado(anyLong(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-race", "bind-1", null, null))
                .isInstanceOf(UnauthorizedException.class);
        verify(providerClient, never()).intercambiarYObtenInfo(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("rechaza acceso a identidad de usuario desactivado")
    void deberiaRechazarUsuarioDesactivadoExistente() throws Exception {
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusMinutes(5);
        when(estadoRepository.findByStateHash(sha256Hex("state-ok")))
                .thenReturn(Optional.of(estado("state-ok", "bind-1", OAuthProvider.GOOGLE, futuro, null, null)));
        when(estadoRepository.marcarUsado(anyLong(), any())).thenReturn(1);
        when(providerClient.intercambiarYObtenInfo(any(), any(), any(), any(), any()))
                .thenReturn(new io.github.jaredmcc4.gtm.dto.auth.OAuthUserInfo(
                        "u@example.com", "U", "sub-1"));
        io.github.jaredmcc4.gtm.domain.IdentidadOAuth identidad =
                io.github.jaredmcc4.gtm.domain.IdentidadOAuth.builder()
                        .usuario(Usuario.builder().id(2L).email("u@example.com").activo(false).build())
                        .provider(OAuthProvider.GOOGLE)
                        .providerSubject("sub-1")
                        .build();
        when(identidadRepository.findByProviderAndProviderSubject(OAuthProvider.GOOGLE, "sub-1"))
                .thenReturn(Optional.of(identidad));

        assertThatThrownBy(() -> service.completar(OAuthProvider.GOOGLE, "code", "state-ok", "bind-1", null, null))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("desactivado");
    }
}
