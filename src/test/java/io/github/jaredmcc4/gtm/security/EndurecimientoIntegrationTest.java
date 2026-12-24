package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.AdjuntoService;
import io.github.jaredmcc4.gtm.services.TareaService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        properties = {
                "app.rate-limit.enabled=true",
                "app.rate-limit.auth-requests=4",
                "app.rate-limit.login-per-account=2",
                "app.rate-limit.recovery-per-account=1",
                "app.rate-limit.read-requests=3",
                "app.limits.storage-bytes-per-user=40"
        }
)
@AutoConfigureMockMvc
@DisplayName("SEC-012 - endurecimiento previo a producción")
class EndurecimientoIntegrationTest {

    private static final MockMultipartFile ARCHIVO = new MockMultipartFile(
            "file", "notas.pdf", "application/pdf", "%PDF-1.7\ncontenido".getBytes());

    @Autowired private MockMvc mockMvc;
    @Autowired private TareaService tareaService;
    @Autowired private AdjuntoService adjuntoService;
    @Autowired private AdjuntoRepository adjuntoRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private TokenRecuperacionRepository tokenRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @MockitoBean private JavaMailSender mailSender;

    private Usuario ana;

    @BeforeEach
    void setUp() {
        limpiar();
        new TransactionTemplate(transactionManager).executeWithoutResult(estado -> {
            Rol rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
            ana = usuarioRepository.save(Usuario.builder().email("ana@example.com").contrasenaHash("hash")
                    .nombreUsuario("Ana").activo(true).roles(Set.of(rol)).build());
        });
    }

    @AfterEach
    void limpiar() {
        adjuntoRepository.deleteAll();
        tareaRepository.deleteAll();
        tokenRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    private Tarea crearTarea() {
        return tareaService.crearTarea(Tarea.builder().titulo("Entrega").build(), ana, null);
    }

    private MockHttpServletRequestBuilder login(String uri, String ip, String email) {
        return post(URI.create(uri)).with(csrf()).with(peticion -> {
            peticion.setRemoteAddr(ip);
            return peticion;
        }).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"Password1!\"}");
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor sesion(String cuenta) {
        return jwt().jwt(token -> token.subject(cuenta).claim("usuarioId", 1L))
                .authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    @Test
    @DisplayName("codificar la URL no evita el límite por IP")
    void limiteConUrlCodificada() throws Exception {
        for (int i = 0; i < 4; i++) {
            mockMvc.perform(login("/api/v2/auth/%6Cogin", "10.0.0.1", "x" + i + "@example.com"))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(login("/api/v2/auth/%6Cogin", "10.0.0.1", "x9@example.com"))
                .andExpect(status().isTooManyRequests());
        mockMvc.perform(login("/api/v2/auth/login", "10.0.0.1", "x9@example.com"))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("limita los intentos contra una cuenta aunque cambie la IP")
    void limiteDeLoginPorCuenta() throws Exception {
        mockMvc.perform(login("/api/v2/auth/login", "10.0.1.1", "victima@example.com"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(login("/api/v2/auth/login", "10.0.1.2", "VICTIMA@example.com"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(login("/api/v2/auth/login", "10.0.1.3", "victima@example.com"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.codigo").value("RATE_LIMITED"));
        mockMvc.perform(login("/api/v2/auth/login", "10.0.1.3", "otra@example.com"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("limita las lecturas de cada cuenta")
    void limiteDeLecturas() throws Exception {
        for (int i = 0; i < 3; i++) {
            assertThat(mockMvc.perform(get("/api/v2/tareas/calendario").with(sesion("lector@example.com")))
                    .andReturn().getResponse().getStatus()).isNotEqualTo(429);
        }
        mockMvc.perform(get("/api/v2/tareas/calendario").with(sesion("lector@example.com")))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @DisplayName("la recuperación no espera al correo y limita los envíos por cuenta")
    void recuperacionAsincronaYLimitada() throws Exception {
        CountDownLatch smtp = new CountDownLatch(1);
        doAnswer(envio -> smtp.await(20, TimeUnit.SECONDS)).when(mailSender).send(any(SimpleMailMessage.class));
        try {
            long inicio = System.nanoTime();
            for (int i = 0; i < 2; i++) {
                mockMvc.perform(post("/api/v2/auth/recuperacion").with(csrf())
                                .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"ana@example.com\"}"))
                        .andExpect(status().isOk());
            }
            assertThat(TimeUnit.NANOSECONDS.toSeconds(System.nanoTime() - inicio)).isLessThan(10);
        } finally {
            smtp.countDown();
        }
        verify(mailSender, after(500).times(1)).send(any(SimpleMailMessage.class));
        assertThat(tokenRepository.count()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"email\":", "[]", "\"texto\""})
    @DisplayName("un JSON inválido responde 400")
    void jsonInvalido(String cuerpo) throws Exception {
        mockMvc.perform(post("/api/v2/auth/recuperacion").with(csrf()).with(peticion -> {
                    peticion.setRemoteAddr("10.0.2." + Math.floorMod(cuerpo.hashCode(), 250));
                    return peticion;
                }).contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("INVALID_REQUEST"));
    }

    @Test
    @DisplayName("los errores de protocolo no se presentan como fallos internos")
    void erroresDeProtocolo() throws Exception {
        mockMvc.perform(get("/api/v2/auth/login")).andExpect(status().isMethodNotAllowed());
        mockMvc.perform(get("/api/v2/tareas/abc").with(sesion("p1@example.com"))).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v2/no-existe").with(sesion("p2@example.com"))).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v2/tareas").with(sesion("p3@example.com")).with(csrf())
                .contentType(MediaType.TEXT_PLAIN).content("x")).andExpect(status().isUnsupportedMediaType());
    }

    @Test
    @DisplayName("un cuerpo JSON desmesurado se rechaza con 413")
    void cuerpoDemasiadoGrande() throws Exception {
        String cuerpo = "{\"email\":\"" + "a".repeat(300_000) + "\",\"password\":\"x\"}";
        mockMvc.perform(post("/api/v2/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isContentTooLarge());
        // Sin Content-Length (chunked) el límite se aplica al leer.
        mockMvc.perform(post("/api/v2/auth/login").with(csrf()).with(peticion -> new SinLongitud(peticion))
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isContentTooLarge());
    }

    @Test
    @DisplayName("eliminar una tarea borra sus archivos solo si la transacción se confirma")
    void eliminarTareaBorraArchivos() {
        Tarea tarea = crearTarea();
        Path archivo = Path.of(adjuntoService.subirAdjunto(tarea.getId(), ARCHIVO, ana.getId()).getPath());

        new TransactionTemplate(transactionManager).executeWithoutResult(estado -> {
            tareaService.eliminarTarea(tarea.getId(), ana.getId());
            estado.setRollbackOnly();
        });
        assertThat(Files.exists(archivo)).isTrue();

        tareaService.eliminarTarea(tarea.getId(), ana.getId());
        assertThat(Files.exists(archivo)).isFalse();
    }

    @Test
    @DisplayName("limita el espacio total de archivos de la cuenta")
    void limiteDeEspacio() {
        Tarea primera = crearTarea();
        Tarea segunda = crearTarea();
        adjuntoService.subirAdjunto(primera.getId(), ARCHIVO, ana.getId());
        adjuntoService.subirAdjunto(segunda.getId(), ARCHIVO, ana.getId());

        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> adjuntoService.subirAdjunto(segunda.getId(), ARCHIVO, ana.getId()))
                .hasFieldOrPropertyWithValue("codigo", "STORAGE_LIMIT_REACHED");
        tareaService.eliminarTarea(primera.getId(), ana.getId());
        adjuntoService.subirAdjunto(segunda.getId(), ARCHIVO, ana.getId());
        tareaService.eliminarTarea(segunda.getId(), ana.getId());
    }

    /** Simula Transfer-Encoding: chunked, que no declara el tamaño. */
    private static final class SinLongitud extends org.springframework.mock.web.MockHttpServletRequest {
        SinLongitud(org.springframework.mock.web.MockHttpServletRequest original) {
            super(original.getServletContext(), original.getMethod(), original.getRequestURI());
            setPathInfo(original.getPathInfo());
            setContentType(original.getContentType());
            setContent(original.getContentAsByteArray());
            java.util.Collections.list(original.getHeaderNames())
                    .forEach(nombre -> {
                        if (!"Content-Type".equalsIgnoreCase(nombre) && !"Content-Length".equalsIgnoreCase(nombre)) {
                            addHeader(nombre, original.getHeader(nombre));
                        }
                    });
            java.util.Collections.list(original.getAttributeNames())
                    .forEach(nombre -> setAttribute(nombre, original.getAttribute(nombre)));
            setParameters(original.getParameterMap());
        }

        @Override
        public int getContentLength() {
            return -1;
        }

        @Override
        public long getContentLengthLong() {
            return -1;
        }
    }
}
