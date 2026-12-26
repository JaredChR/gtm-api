package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("Perfil y sesiones v2 - listado, revocación y cambio de contraseña")
class ProfileSessionsIntegrationTest {

    private static final String EMAIL = "perfil@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;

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
                .zonaHoraria("America/Costa_Rica")
                .activo(true)
                .roles(Set.of(userRole))
                .build());
    }

    private CsrfData csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfData(result.getResponse().getCookie("XSRF-TOKEN"),
                body.path("data").path("token").asText());
    }

    private MvcResult login(String password, CsrfData csrf) throws Exception {
        return mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "email", EMAIL, "password", password))))
                .andReturn();
    }

    @Test
    @DisplayName("lista sesiones propias, revoca una ajena y marca la actual")
    void listarYRevocarSesiones() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login1 = login(PASSWORD, csrf);
        MvcResult login2 = login(PASSWORD, csrf);
        assertThat(login1.getResponse().getStatus()).isEqualTo(200);
        assertThat(login2.getResponse().getStatus()).isEqualTo(200);
        Cookie session1 = login1.getResponse().getCookie("gtm_session");
        Cookie refresh1 = login1.getResponse().getCookie("gtm_refresh");
        Cookie refresh2 = login2.getResponse().getCookie("gtm_refresh");

        MvcResult listado = mockMvc.perform(get("/api/v2/auth/sesiones")
                        .cookie(session1, refresh1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[?(@.actual == true)]").exists())
                .andReturn();
        JsonNode sesiones = objectMapper.readTree(listado.getResponse().getContentAsString())
                .path("data");
        List<Long> ids = new ArrayList<>();
        long actualId = -1;
        for (JsonNode sesion : sesiones) {
            ids.add(sesion.path("id").asLong());
            if (sesion.path("actual").asBoolean()) {
                actualId = sesion.path("id").asLong();
            }
        }
        assertThat(ids).hasSize(2);
        assertThat(actualId).isPositive();
        long actualIdFinal = actualId;
        long otraId = ids.stream().filter(id -> id != actualIdFinal).findFirst().orElseThrow();

        mockMvc.perform(delete("/api/v2/auth/sesiones/" + otraId)
                        .cookie(session1, refresh1, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk());

        // La sesión actual sigue vigente tras revocar la otra.
        Cookie renovado = mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh1)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getCookie("gtm_refresh");
        // El dispositivo cerrado intenta renovar con normalidad: no es un robo y no cierra las demás.
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh2)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), renovado)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("cambiar contraseña revoca todas las sesiones y permite nuevo login")
    void cambiarPasswordRevocaSesiones() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(PASSWORD, csrf);
        Cookie session = login.getResponse().getCookie("gtm_session");
        Cookie refresh = login.getResponse().getCookie("gtm_refresh");

        mockMvc.perform(patch("/api/v2/usuarios/cambiar-password")
                        .cookie(session, refresh, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contrasenaActual\":\"" + PASSWORD
                                + "\",\"nuevaContrasena\":\"NuevaPassword2!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrf.cookie(), refresh)
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
        assertThat(login(PASSWORD, csrf).getResponse().getStatus()).isEqualTo(401);
        assertThat(login("NuevaPassword2!", csrf).getResponse().getStatus()).isEqualTo(200);
    }

    @Test
    @DisplayName("perfil v2 actualiza nombre y zona horaria y rechaza zona inválida")
    void actualizarPerfil() throws Exception {
        CsrfData csrf = csrf();
        MvcResult login = login(PASSWORD, csrf);
        Cookie session = login.getResponse().getCookie("gtm_session");

        mockMvc.perform(put("/api/v2/usuarios/perfil")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombreUsuario\":\"Nuevo Nombre\",\"zonaHoraria\":\"Europe/Madrid\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.nombreUsuario").value("Nuevo Nombre"))
                .andExpect(jsonPath("$.data.zonaHoraria").value("Europe/Madrid"));

        mockMvc.perform(put("/api/v2/usuarios/perfil")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"zonaHoraria\":\"No/Existe\"}"))
                .andExpect(status().isBadRequest());
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
