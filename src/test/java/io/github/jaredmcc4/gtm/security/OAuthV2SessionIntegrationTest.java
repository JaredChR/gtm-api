package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.IdentidadOAuth;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.dto.auth.OAuthUserInfo;
import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.IdentidadOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.OAuthProviderClient;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        properties = {
                "oauth.google.client-id=test-google-client-id",
                "oauth.google.client-secret=test-google-client-secret",
                "oauth.google.redirect-uri=http://localhost:3000/auth/callback/google",
                "oauth.google.token-uri=http://localhost:9999/token",
                "oauth.google.user-info-uri=http://localhost:9999/userinfo"
        }
)
@AutoConfigureMockMvc
@Transactional
@DisplayName("OAuth v2 - state de un solo uso, PKCE y vinculación de identidad")
class OAuthV2SessionIntegrationTest {

    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private IdentidadOAuthRepository identidadOAuthRepository;
    @Autowired private EstadoOAuthRepository estadoOAuthRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @MockitoBean private OAuthProviderClient oauthProviderClient;

    private Rol rolUser;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        estadoOAuthRepository.deleteAll();
        identidadOAuthRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        rolUser = rolRepository.save(Rol.builder().nombreRol("USER").build());
    }

    private CsrfData csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfData(result.getResponse().getCookie("XSRF-TOKEN"),
                body.path("data").path("token").asText());
    }

    private Map<String, String> queryParams(String url) {
        Map<String, String> params = new HashMap<>();
        String query = URI.create(url).getRawQuery();
        for (String pair : query.split("&")) {
            String[] parts = pair.split("=", 2);
            params.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return params;
    }

    private StartData startGoogle() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/oauth/google/start"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.provider").value("google"))
                .andReturn();
        Cookie oauthCookie = result.getResponse().getCookie("gtm_oauth_state");
        assertThat(oauthCookie).isNotNull();
        assertThat(oauthCookie.isHttpOnly()).isTrue();
        assertThat(oauthCookie.getPath()).isEqualTo("/api/v2/auth/oauth");
        String authorizationUrl = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("authorizationUrl").asText();
        Map<String, String> params = queryParams(authorizationUrl);
        assertThat(params.get("code_challenge_method")).isEqualTo("S256");
        assertThat(params.get("state")).isNotBlank();
        assertThat(params.get("code_challenge")).isNotBlank();
        return new StartData(authorizationUrl, params.get("state"), oauthCookie);
    }

    @Test
    @DisplayName("inicia con state+PKCE, valida callback, crea cookies y evita reutilizar state")
    void flujoCompletoConStateUnicoYPkce() throws Exception {
        CsrfData csrf = csrf();
        StartData inicio = startGoogle();
        Map<String, String> params = queryParams(inicio.authorizationUrl());
        assertThat(params.get("redirect_uri")).isEqualTo("http://localhost:3000/auth/callback/google");
        assertThat(params.get("scope")).contains("email");

        when(oauthProviderClient.intercambiarYObtenInfo(
                eq(OAuthProvider.GOOGLE), any(), eq("auth-code"), anyString(), anyString()))
                .thenReturn(new OAuthUserInfo("oauth@example.com", "OAuth User", "google-sub-1"));

        MvcResult callback = mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(csrf.cookie(), inicio.oauthCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", inicio.state()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("oauth@example.com"))
                .andExpect(jsonPath("$.data.jwtToken").doesNotExist())
                .andReturn();

        ArgumentCaptor<String> verifierCaptor = ArgumentCaptor.forClass(String.class);
        verify(oauthProviderClient).intercambiarYObtenInfo(
                eq(OAuthProvider.GOOGLE), any(), eq("auth-code"), anyString(), verifierCaptor.capture());
        String esperadoChallenge = Base64.getUrlEncoder().withoutPadding().encodeToString(
                MessageDigest.getInstance("SHA-256").digest(verifierCaptor.getValue().getBytes(StandardCharsets.UTF_8)));
        assertThat(params.get("code_challenge")).isEqualTo(esperadoChallenge);

        Cookie session = callback.getResponse().getCookie("gtm_session");
        Cookie refresh = callback.getResponse().getCookie("gtm_refresh");
        assertThat(session).isNotNull();
        assertThat(refresh).isNotNull();
        assertThat(callback.getResponse().getHeaders("Set-Cookie"))
                .anyMatch(h -> h.startsWith("gtm_session=") && h.contains("HttpOnly"))
                .anyMatch(h -> h.startsWith("gtm_refresh=") && h.contains("HttpOnly"))
                .anyMatch(h -> h.startsWith("gtm_oauth_state=") && h.contains("Max-Age=0"));

        assertThat(identidadOAuthRepository
                .findByProviderAndProviderSubject(OAuthProvider.GOOGLE, "google-sub-1"))
                .isPresent();

        mockMvc.perform(get("/api/v2/auth/sesion").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("oauth@example.com"));

        // Reutilizar el mismo state falla aunque se reenvíe la cookie anterior.
        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(csrf.cookie(), inicio.oauthCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", inicio.state()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("rechaza callback sin cookie de navegador, con state inválido o sin CSRF")
    void rechazaCallbackInvalido() throws Exception {
        CsrfData csrf = csrf();
        StartData inicio = startGoogle();

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", inicio.state()))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(csrf.cookie(), inicio.oauthCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", "state-falso"))))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(inicio.oauthCookie())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", inicio.state()))))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("no vincula automáticamente OAuth a una cuenta local con el mismo correo")
    void rechazaColisionDeCorreoLocal() throws Exception {
        usuarioRepository.save(Usuario.builder()
                .email("existente@example.com")
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Existente")
                .activo(true)
                .roles(Set.of(rolUser))
                .build());
        CsrfData csrf = csrf();
        StartData inicio = startGoogle();
        when(oauthProviderClient.intercambiarYObtenInfo(
                eq(OAuthProvider.GOOGLE), any(), eq("auth-code"), anyString(), anyString()))
                .thenReturn(new OAuthUserInfo("existente@example.com", "Otro", "google-sub-2"));

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(csrf.cookie(), inicio.oauthCookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "auth-code", "state", inicio.state()))))
                .andExpect(status().isConflict());

        assertThat(identidadOAuthRepository
                .findByProviderAndProviderSubject(OAuthProvider.GOOGLE, "google-sub-2"))
                .isEmpty();
    }

    @Test
    @DisplayName("una cuenta autenticada puede vincular un proveedor con state propio")
    void vinculaProveedorDesdeSesionAutenticada() throws Exception {
        Usuario local = usuarioRepository.save(Usuario.builder()
                .email("local@example.com")
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Local")
                .activo(true)
                .roles(Set.of(rolUser))
                .build());
        CsrfData csrf = csrf();
        MvcResult login = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", "local@example.com", "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        Cookie session = login.getResponse().getCookie("gtm_session");

        MvcResult linkStart = mockMvc.perform(post("/api/v2/auth/oauth/google/link/start")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        String url = objectMapper.readTree(linkStart.getResponse().getContentAsString())
                .path("data").path("authorizationUrl").asText();
        Cookie oauthCookie = linkStart.getResponse().getCookie("gtm_oauth_state");
        String state = queryParams(url).get("state");

        when(oauthProviderClient.intercambiarYObtenInfo(
                eq(OAuthProvider.GOOGLE), any(), eq("link-code"), anyString(), anyString()))
                .thenReturn(new OAuthUserInfo("local@example.com", "Local", "google-sub-link"));

        // El JWT sigue siendo válido tras cerrar la sesión, pero ya no permite dejar un acceso duradero.
        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(session, csrf.cookie(), oauthCookie)
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "link-code", "state", state))))
                .andExpect(status().isUnauthorized());
        assertThat(identidadOAuthRepository.findAll()).isEmpty();

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(session, login.getResponse().getCookie("gtm_refresh"), csrf.cookie(), oauthCookie)
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "link-code", "state", state))))
                .andExpect(status().isOk());

        var identidad = identidadOAuthRepository
                .findByProviderAndProviderSubject(OAuthProvider.GOOGLE, "google-sub-link")
                .orElseThrow();
        assertThat(identidad.getUsuario().getId()).isEqualTo(local.getId());
    }

    @Test
    @DisplayName("lista solo los proveedores vinculados a la cuenta autenticada")
    void listaProveedoresVinculadosDeLaCuentaPropia() throws Exception {
        Usuario propio = crearUsuarioLocal("propio@example.com");
        Usuario ajeno = crearUsuarioLocal("ajeno@example.com");
        identidadOAuthRepository.save(IdentidadOAuth.builder()
                .usuario(propio).provider(OAuthProvider.GITHUB).providerSubject("gh-propio").build());
        identidadOAuthRepository.save(IdentidadOAuth.builder()
                .usuario(ajeno).provider(OAuthProvider.GOOGLE).providerSubject("google-ajeno").build());
        SesionData sesion = iniciarSesionLocal(csrf(), "propio@example.com");

        mockMvc.perform(get("/api/v2/auth/identidades").cookie(sesion.access()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0]").value("GITHUB"))
                .andExpect(content().string(not(containsString("gh-propio"))));
    }

    @Test
    @DisplayName("desvincula solo el proveedor propio y lo comunica si no existe")
    void desvinculaProveedorPropio() throws Exception {
        Usuario propio = crearUsuarioLocal("propio@example.com");
        Usuario ajeno = crearUsuarioLocal("ajeno@example.com");
        for (Usuario usuario : java.util.List.of(propio, ajeno)) {
            identidadOAuthRepository.save(IdentidadOAuth.builder().usuario(usuario)
                    .provider(OAuthProvider.GITHUB).providerSubject("gh-" + usuario.getId()).build());
        }
        CsrfData csrf = csrf();
        SesionData sesion = iniciarSesionLocal(csrf, "propio@example.com");
        var peticion = delete("/api/v2/auth/identidades/github")
                .cookie(sesion.access(), csrf.cookie()).header("X-XSRF-TOKEN", csrf.token());

        mockMvc.perform(peticion).andExpect(status().isOk());
        assertThat(identidadOAuthRepository.findByUsuarioId(propio.getId())).isEmpty();
        assertThat(identidadOAuthRepository.findByUsuarioId(ajeno.getId())).hasSize(1);
        mockMvc.perform(peticion).andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v2/auth/identidades/github").cookie(csrf.cookie())
                .header("X-XSRF-TOKEN", csrf.token())).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("el listado de proveedores exige sesión")
    void listarProveedoresExigeSesion() throws Exception {
        mockMvc.perform(get("/api/v2/auth/identidades"))
                .andExpect(status().isUnauthorized());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    @DisplayName("solo sustituye la sesión si sigue abierta al volver del proveedor")
    void vincularRevocaLaSesionAnterior(boolean cerrarDuranteIntercambio) throws Exception {
        crearUsuarioLocal("local@example.com");
        CsrfData csrf = csrf();
        SesionData sesion = iniciarSesionLocal(csrf, "local@example.com");

        MvcResult linkStart = mockMvc.perform(post("/api/v2/auth/oauth/google/link/start")
                        .cookie(sesion.access(), csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        String url = objectMapper.readTree(linkStart.getResponse().getContentAsString())
                .path("data").path("authorizationUrl").asText();
        when(oauthProviderClient.intercambiarYObtenInfo(
                eq(OAuthProvider.GOOGLE), any(), eq("link-code"), anyString(), anyString()))
                .thenAnswer(invocation -> {
                    if (cerrarDuranteIntercambio) refreshTokenRepository.deleteAllInBatch();
                    return new OAuthUserInfo("local@example.com", "Local", "google-sub-unica");
                });

        mockMvc.perform(post("/api/v2/auth/oauth/google/callback")
                        .cookie(sesion.access(), sesion.refresh(), csrf.cookie(),
                                linkStart.getResponse().getCookie("gtm_oauth_state"))
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "code", "link-code", "state", queryParams(url).get("state")))))
                .andExpect(cerrarDuranteIntercambio ? status().isUnauthorized() : status().isOk());

        assertThat(identidadOAuthRepository.count()).isEqualTo(cerrarDuranteIntercambio ? 0 : 1);
        assertThat(refreshTokenRepository.findAll())
                .filteredOn(token -> !Boolean.TRUE.equals(token.getRevoked()))
                .hasSize(cerrarDuranteIntercambio ? 0 : 1);
    }

    private Usuario crearUsuarioLocal(String email) {
        return usuarioRepository.save(Usuario.builder()
                .email(email)
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Local")
                .activo(true)
                .roles(new HashSet<>(Set.of(rolUser)))
                .build());
    }

    private SesionData iniciarSesionLocal(CsrfData csrf, String email) throws Exception {
        MvcResult login = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return new SesionData(login.getResponse().getCookie("gtm_session"),
                login.getResponse().getCookie("gtm_refresh"));
    }

    private record SesionData(Cookie access, Cookie refresh) {
    }

    private record CsrfData(Cookie cookie, String token) {
    }

    private record StartData(String authorizationUrl, String state, Cookie oauthCookie) {
    }
}
