package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.SesionService;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("Sesión web v2 - cookies HttpOnly, CSRF y rotación")
class AuthV2SessionIntegrationTest {

    private static final String EMAIL = "estudiante@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private SesionService sesiones;
    @Autowired private EntityManager em;

    @Test
    void limitaDiezSesionesYRetiraLaMasAntigua() {
        Usuario usuario = usuarioRepository.findByEmailWithRoles(EMAIL).orElseThrow();
        var primera = sesiones.iniciarSesionParaUsuario(usuario);
        for (int i = 0; i < 10; i++) {
            sesiones.iniciarSesionParaUsuario(usuario);
        }
        assertThat(sesiones.listarSesionesActivas(usuario.getId(), primera.refreshToken()))
                .hasSize(10).noneMatch(s -> s.isActual());
    }

    @Test
    void laInactividadSeMideEnPeriodosDe24HorasUtc() {
        Usuario usuario = usuarioRepository.findByEmailWithRoles(EMAIL).orElseThrow();
        var inicial = sesiones.iniciarSesionParaUsuario(usuario);
        assertThat(inicial.refreshTtl()).isEqualTo(java.time.Duration.ofDays(14));
        var renovada = sesiones.renovarSesion(inicial.refreshToken());
        assertThat(renovada.refreshTtl()).isEqualTo(java.time.Duration.ofDays(14));
    }

    @Test
    void rotarConservaElLimiteAbsoluto() {
        Usuario usuario = usuarioRepository.findByEmailWithRoles(EMAIL).orElseThrow();
        var primera = sesiones.iniciarSesionParaUsuario(usuario);
        var ahora = TiempoUtc.ahora();
        em.createNativeQuery("UPDATE refresh_tokens SET session_started_at = ?1 WHERE usuario_id = ?2")
                .setParameter(1, ahora.minusDays(30).plusMinutes(5)).setParameter(2, usuario.getId())
                .executeUpdate();
        em.clear();
        var nueva = sesiones.renovarSesion(primera.refreshToken());
        assertThat(nueva.expiresIn()).isBetween(1L, 300000L);
        assertThat(sesiones.listarSesionesActivas(usuario.getId(), nueva.refreshToken()))
                .singleElement().satisfies(s -> assertThat(s.getExpiraEn()).isBefore(ahora.plusMinutes(6)));
    }

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        usuarioRepository.save(Usuario.builder()
                .email(EMAIL)
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Estudiante")
                .activo(true)
                .roles(Set.of(userRole))
                .build());
    }

    private CsrfData csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfData(cookie, body.path("data").path("token").asText());
    }

    private MvcResult login(CsrfData csrf) throws Exception {
        return mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(EMAIL))
                .andExpect(jsonPath("$.data.jwtToken").doesNotExist())
                .andExpect(jsonPath("$.data.tokens").doesNotExist())
                .andReturn();
    }

    @Test
    @DisplayName("login crea cookies HttpOnly, SameSite=Lax y sin tokens en JSON")
    void loginCreaCookiesSeguras() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(csrf);

        Cookie access = login.getResponse().getCookie("gtm_session");
        Cookie refresh = login.getResponse().getCookie("gtm_refresh");
        assertThat(access).isNotNull();
        assertThat(refresh).isNotNull();
        assertThat(access.getMaxAge()).isEqualTo(900);
        assertThat(refresh.getMaxAge()).isEqualTo(14 * 86400);
        assertThat(refresh.getPath()).isEqualTo("/api/v2/auth");
        List<String> headers = login.getResponse().getHeaders("Set-Cookie");
        assertThat(headers)
                .anyMatch(h -> h.startsWith("gtm_session=") && h.contains("HttpOnly") && h.contains("SameSite=Lax"))
                .anyMatch(h -> h.startsWith("gtm_refresh=") && h.contains("HttpOnly") && h.contains("SameSite=Lax"));

        mockMvc.perform(get("/api/v2/auth/sesion").cookie(access))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value(EMAIL));
        mockMvc.perform(get("/api/v2/auth/sesion"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("escrituras v2 sin CSRF se rechazan con 403")
    void escrituraSinCsrfEsRechazada() throws Exception {
        mockMvc.perform(post("/api/v2/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("refresh rota el token y su reutilización revoca toda la sesión")
    void rotacionYReutilizacionDeRefresh() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(csrf);
        Cookie refresh1 = login.getResponse().getCookie("gtm_refresh");

        MvcResult refreshed = mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh1)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie refresh2 = refreshed.getResponse().getCookie("gtm_refresh");
        assertThat(refresh2).isNotNull();
        assertThat(refresh2.getValue()).isNotEqualTo(refresh1.getValue());

        // Reutilizar el refresh anterior detecta robo y revoca también el vigente.
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh1)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh2)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("recursos v2 aceptan cookie de sesión y exigen CSRF en escrituras")
    void recursosV2ConCookieYCsrf() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(csrf);
        Cookie session = login.getResponse().getCookie("gtm_session");

        mockMvc.perform(get("/api/v2/tareas").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());

        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Preparar examen\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.titulo").value("Preparar examen"));

        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Sin CSRF\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v2/tareas"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("una lectura autenticada no expira la cookie CSRF para escrituras posteriores")
    void lecturaAutenticadaConservaCookieCsrf() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(csrf);
        Cookie session = login.getResponse().getCookie("gtm_session");

        MvcResult lectura = mockMvc.perform(get("/api/v2/usuarios/perfil")
                        .cookie(session, csrf.cookie()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(lectura.getResponse().getHeaders("Set-Cookie"))
                .noneMatch(h -> h.startsWith("XSRF-TOKEN="));

        mockMvc.perform(put("/api/v2/usuarios/perfil")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"Nombre CSRF\",\"zonaHoraria\":\"UTC\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nombreUsuario").value("Nombre CSRF"));
    }

    @Test
    @DisplayName("logout limpia cookies y revoca el refresh")
    void logoutRevocaSesion() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(csrf);
        Cookie refresh = login.getResponse().getCookie("gtm_refresh");

        MvcResult logout = mockMvc.perform(post("/api/v2/auth/logout")
                        .cookie(csrf.cookie(), refresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(logout.getResponse().getHeaders("Set-Cookie"))
                .anyMatch(h -> h.startsWith("gtm_refresh=") && h.contains("Max-Age=0"));

        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
