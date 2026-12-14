package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("FE-013 - salud administrativa autorizada")
class AdminHealthIntegrationTest {

    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        Rol adminRole = rolRepository.save(Rol.builder().nombreRol("ADMIN").build());
        usuarioRepository.save(Usuario.builder()
                .email("user-health@example.com")
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Usuario")
                .activo(true)
                .roles(Set.of(userRole))
                .build());
        usuarioRepository.save(Usuario.builder()
                .email("admin-health@example.com")
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Admin")
                .activo(true)
                .roles(Set.of(adminRole))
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

    private Cookie login(String email, CsrfData csrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("gtm_session");
    }

    @Test
    @DisplayName("solo ADMIN accede a /api/v2/admin/health y la respuesta no filtra detalles")
    void deberiaExigirRolAdmin() throws Exception {
        mockMvc.perform(get("/api/v2/admin/health"))
                .andExpect(status().isUnauthorized());

        CsrfData csrf = csrf();
        Cookie usuario = login("user-health@example.com", csrf);
        mockMvc.perform(get("/api/v2/admin/health").cookie(usuario))
                .andExpect(status().isForbidden());

        Cookie admin = login("admin-health@example.com", csrf);
        MvcResult resultado = mockMvc.perform(get("/api/v2/admin/health").cookie(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").exists())
                .andExpect(jsonPath("$.data.checkedAt").exists())
                .andExpect(jsonPath("$.data.components").exists())
                .andReturn();
        String contenido = resultado.getResponse().getContentAsString();
        assertThat(contenido).doesNotContain("password").doesNotContain("jdbc").doesNotContain("secret");
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
