package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        properties = {
                "app.rate-limit.enabled=true",
                "app.rate-limit.auth-requests=1000",
                "app.rate-limit.login-per-account=3"
        }
)
@AutoConfigureMockMvc
@DisplayName("SEC-012 - agotar el cupo de login no bloquea al titular en su navegador")
class DispositivoConocidoIntegrationTest {

    private static final String PASSWORD = "PasswordSegura1!";
    private static final String COOKIE = "gtm_device";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private TokenRecuperacionRepository tokenRecuperacionRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TransactionTemplate transacciones;
    @MockitoBean private JavaMailSender mailSender;

    private Rol rol;
    private Cookie csrfCookie;
    private String csrfToken;

    @BeforeEach
    void preparar() throws Exception {
        limpiar();
        rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
        MockHttpServletResponse csrf = mockMvc.perform(get("/api/v2/auth/csrf")).andReturn().getResponse();
        csrfCookie = csrf.getCookie("XSRF-TOKEN");
        csrfToken = objectMapper.readTree(csrf.getContentAsString()).path("data").path("token").asText();
    }

    @AfterEach
    void limpiar() {
        tokenRecuperacionRepository.deleteAll();
        refreshTokenRepository.deleteAll();
        tareaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    @Test
    @DisplayName("el navegador conocido entra durante el ataque y tiene su propio límite")
    void navegadorConocidoTieneCupoPropio() throws Exception {
        String email = cuenta("titular");
        Cookie conocido = login(email, PASSWORD, null).getCookie(COOKIE);
        assertThat(conocido).isNotNull();
        assertThat(conocido.isHttpOnly()).isTrue();
        assertThat(conocido.getValue()).doesNotContain("titular");

        agotarCupo(email);
        assertThat(login(email, PASSWORD, null).getStatus()).isEqualTo(429);
        assertThat(login(email, PASSWORD, conocido).getStatus()).isEqualTo(200);

        login(email, "Incorrecta1!", conocido);
        login(email, "Incorrecta1!", conocido);
        assertThat(login(email, PASSWORD, conocido).getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("una cookie manipulada o de otra cuenta no da cupo adicional")
    void cookieAjenaNoSirve() throws Exception {
        String victima = cuenta("victima");
        String atacante = cuenta("atacante");
        Cookie ajena = login(atacante, PASSWORD, null).getCookie(COOKIE);
        assertThat(ajena).isNotNull();
        agotarCupo(victima);

        String firma = ajena.getValue().substring(ajena.getValue().indexOf('.'));
        for (String valor : new String[]{ajena.getValue(), "9999999999" + firma, "x", ".", "1.", "9999999999.***"}) {
            assertThat(login(victima, PASSWORD, new Cookie(COOKIE, valor)).getStatus()).as(valor).isEqualTo(429);
        }
    }

    @Test
    @DisplayName("restablecer la contraseña por correo da acceso desde un navegador nuevo")
    void restablecerReconoceElNavegador() throws Exception {
        String email = cuenta("recupera");
        agotarCupo(email);

        assertThat(enviar(post("/api/v2/auth/recuperacion"), Map.of("email", email), null).getStatus()).isEqualTo(200);
        ArgumentCaptor<SimpleMailMessage> correo = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, Mockito.timeout(5000)).send(correo.capture());
        String token = correo.getValue().getText().split("token=")[1].split("\\s")[0];

        MockHttpServletResponse respuesta = enviar(post("/api/v2/auth/restablecer"),
                Map.of("token", token, "nuevaPassword", "NuevaPassword2!"), null);
        assertThat(respuesta.getStatus()).isEqualTo(200);
        assertThat(login(email, "NuevaPassword2!", respuesta.getCookie(COOKIE)).getStatus()).isEqualTo(200);
    }

    private String cuenta(String nombre) {
        // Correo distinto por prueba: el limitador en memoria se comparte.
        String email = nombre + "@example.com";
        transacciones.executeWithoutResult(estado -> usuarioRepository.save(Usuario.builder()
                .email(email).nombreUsuario(nombre).activo(true)
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .roles(Set.of(rolRepository.findById(rol.getId()).orElseThrow())).build()));
        return email;
    }

    private void agotarCupo(String email) throws Exception {
        for (int i = 0; i < 3; i++) {
            login(email, "Incorrecta1!", null);
        }
    }

    private MockHttpServletResponse login(String email, String password, Cookie dispositivo) throws Exception {
        return enviar(post("/api/v2/auth/login"), Map.of("email", email, "password", password), dispositivo);
    }

    private MockHttpServletResponse enviar(MockHttpServletRequestBuilder peticion, Map<String, String> cuerpo,
                                           Cookie dispositivo) throws Exception {
        peticion.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken)
                .contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(cuerpo));
        if (dispositivo != null) {
            peticion.cookie(dispositivo);
        }
        return mockMvc.perform(peticion).andReturn().getResponse();
    }
}
