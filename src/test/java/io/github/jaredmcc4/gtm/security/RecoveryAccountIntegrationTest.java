package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@DisplayName("SEC-010/011 - recuperación de contraseña y eliminación de cuenta")
class RecoveryAccountIntegrationTest {

    private static final String EMAIL = "recuperacion@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private TokenRecuperacionRepository tokenRecuperacionRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Autowired private org.springframework.transaction.support.TransactionTemplate transacciones;
    @MockitoBean private JavaMailSender mailSender;

    private Usuario usuario;

    // Sin transacción de prueba: el correo solo sale al confirmar.
    @org.junit.jupiter.api.AfterEach
    void limpiar() {
        tokenRecuperacionRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        tareaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    @BeforeEach
    void setUp() {
        reset(mailSender);
        limpiar();
        transacciones.executeWithoutResult(estado -> crearUsuario());
    }

    private void crearUsuario() {
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        usuario = usuarioRepository.save(Usuario.builder()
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
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfData(result.getResponse().getCookie("XSRF-TOKEN"), body.path("data").path("token").asText());
    }

    private MvcResult login(String password, CsrfData csrf) throws Exception {
        return mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\",\"password\":\"" + password + "\"}"))
                .andReturn();
    }

    @Test
    @DisplayName("recuperación envía enlace de un solo uso y revoca sesiones")
    void recuperacionYRestablecimiento() throws Exception {
        CsrfData csrf = csrf();
        mockMvc.perform(post("/api/v2/auth/recuperacion")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + EMAIL + "\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, org.mockito.Mockito.timeout(5000)).send(captor.capture());
        String text = captor.getValue().getText();
        Matcher matcher = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(text);
        assertThat(matcher.find()).isTrue();
        String token = matcher.group(1);

        mockMvc.perform(post("/api/v2/auth/restablecer")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "token", token, "nuevaPassword", "NuevaPassword2!"))))
                .andExpect(status().isOk());

        // Un solo uso: el mismo token ya no es válido.
        mockMvc.perform(post("/api/v2/auth/restablecer")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "token", token, "nuevaPassword", "OtraPassword3!"))))
                .andExpect(status().isBadRequest());

        assertThat(login(PASSWORD, csrf).getResponse().getStatus()).isEqualTo(401);
        assertThat(login("NuevaPassword2!", csrf).getResponse().getStatus()).isEqualTo(200);

        // Correo desconocido responde genérico y no envía correo.
        reset(mailSender);
        mockMvc.perform(post("/api/v2/auth/recuperacion")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nadie@example.com\"}"))
                .andExpect(status().isOk());
        verify(mailSender, org.mockito.Mockito.after(300).never()).send(any(SimpleMailMessage.class));
    }

    @Test
    @DisplayName("eliminar cuenta exige contraseña, borra datos y revoca sesión")
    void eliminacionDeCuenta() throws Exception {
        CsrfData csrf = csrf();
        MvcResult loginResult = login(PASSWORD, csrf);
        assertThat(loginResult.getResponse().getStatus()).isEqualTo(200);
        Cookie session = loginResult.getResponse().getCookie("gtm_session");

        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Tarea antes de eliminar\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v2/auth/cuenta/eliminar")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"incorrecta\"}"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v2/auth/cuenta/eliminar")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"" + PASSWORD + "\"}"))
                .andExpect(status().isOk());

        assertThat(usuarioRepository.findById(usuario.getId())).isEmpty();
        assertThat(tareaRepository.findAllByUsuarioId(usuario.getId())).isEmpty();
        mockMvc.perform(get("/api/v2/auth/sesion").cookie(session))
                .andExpect(status().isUnauthorized());
        assertThat(login(PASSWORD, csrf).getResponse().getStatus()).isEqualTo(401);
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
