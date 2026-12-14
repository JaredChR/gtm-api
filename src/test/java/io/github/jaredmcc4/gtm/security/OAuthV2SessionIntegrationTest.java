package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.SocialLoginRequest;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.SocialAuthService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("OAuth v2 - sesión por cookies tras validar proveedor")
class OAuthV2SessionIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @MockitoBean private SocialAuthService socialAuthService;

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        usuario = usuarioRepository.save(Usuario.builder()
                .email("oauth@example.com")
                .contrasenaHash("hash-oauth")
                .nombreUsuario("OAuth User")
                .activo(true)
                .roles(Set.of(userRole))
                .build());
    }

    @Test
    @DisplayName("crea cookies HttpOnly sin exponer tokens y permite refrescar la sesión")
    void deberiaCrearSesionPorCookies() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        JsonNode csrfBody = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        String csrfToken = csrfBody.path("data").path("token").asText();

        when(socialAuthService.autenticarUsuario(any(SocialLoginRequest.class))).thenReturn(usuario);

        MvcResult login = mockMvc.perform(post("/api/v2/auth/oauth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"code\":\"codigo-de-prueba\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("oauth@example.com"))
                .andExpect(jsonPath("$.data.jwtToken").doesNotExist())
                .andExpect(jsonPath("$.data.refreshToken").doesNotExist())
                .andReturn();

        Cookie session = login.getResponse().getCookie("gtm_session");
        Cookie refresh = login.getResponse().getCookie("gtm_refresh");
        assertThat(session).isNotNull();
        assertThat(refresh).isNotNull();
        assertThat(login.getResponse().getHeaders("Set-Cookie"))
                .anyMatch(h -> h.startsWith("gtm_session=") && h.contains("HttpOnly"))
                .anyMatch(h -> h.startsWith("gtm_refresh=") && h.contains("HttpOnly"));

        mockMvc.perform(get("/api/v2/auth/sesion").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("oauth@example.com"));

        mockMvc.perform(post("/api/v2/auth/refresh")
                        .cookie(csrfCookie, refresh)
                        .header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v2/auth/oauth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"provider\":\"GOOGLE\",\"code\":\"codigo-de-prueba\"}"))
                .andExpect(status().isForbidden());
    }
}
