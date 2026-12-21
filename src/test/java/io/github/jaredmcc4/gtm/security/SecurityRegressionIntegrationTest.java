package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.SubtareaRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("GTM-QA-007 - regresión de seguridad API v2")
class SecurityRegressionIntegrationTest {

    private static final String PASSWORD = "PasswordSegura1!";
    private static final String OWNER = "owner-seg@example.com";
    private static final String INTRUDER = "intruder-seg@example.com";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private SubtareaRepository subtareaRepository;
    @Autowired private EtiquetaRepository etiquetaRepository;
    @Autowired private AdjuntoRepository adjuntoRepository;
    @Autowired private RecordatorioRepository recordatorioRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    @Value("${app.upload.dir}")
    private String uploadDir;

    @BeforeEach
    void setUp() {
        refreshTokenRepository.deleteAll();
        adjuntoRepository.deleteAll();
        recordatorioRepository.deleteAll();
        subtareaRepository.deleteAll();
        tareaRepository.deleteAll();
        etiquetaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        for (String email : Set.of(OWNER, INTRUDER)) {
            usuarioRepository.save(Usuario.builder()
                    .email(email)
                    .contrasenaHash(passwordEncoder.encode(PASSWORD))
                    .nombreUsuario(email.substring(0, 6))
                    .zonaHoraria("America/Costa_Rica")
                    .activo(true)
                    .roles(Set.of(userRole))
                    .build());
        }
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
        Cookie session = result.getResponse().getCookie("gtm_session");
        assertThat(session).isNotNull();
        return session;
    }

    @Test
    @DisplayName("otra cuenta no puede leer ni mutar tareas, etiquetas, subtareas, recordatorios ni adjuntos")
    void aislamientoEntreCuentas() throws Exception {
        CsrfData csrf = csrf();
        Cookie ownerSession = login(OWNER, csrf);
        Cookie intruderSession = login(INTRUDER, csrf);

        MvcResult labelResult = mockMvc.perform(post("/api/v2/etiquetas")
                        .cookie(ownerSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Privada\",\"colorHex\":\"#24547A\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long labelId = objectMapper.readTree(labelResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MvcResult taskResult = mockMvc.perform(post("/api/v2/tareas")
                        .cookie(ownerSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "titulo", "Tarea privada del propietario",
                                "etiquetasIds", java.util.List.of(labelId)))))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = objectMapper.readTree(taskResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MockMultipartFile file = new MockMultipartFile(
                "file", "privado.txt", "text/plain",
                "contenido privado de prueba".getBytes(StandardCharsets.UTF_8));
        MvcResult uploadResult = mockMvc.perform(multipart("/api/v2/adjuntos/tarea/{id}", taskId)
                        .file(file)
                        .cookie(ownerSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.path").doesNotExist())
                .andReturn();
        long attachmentId = objectMapper.readTree(uploadResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();
        String storedPath = adjuntoRepository.findById(attachmentId).orElseThrow().getPath();
        Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        assertThat(Paths.get(storedPath).toAbsolutePath().normalize()).startsWith(uploadRoot);
        assertThat(storedPath).doesNotContain("static");

        mockMvc.perform(get("/api/v2/tareas/{id}", taskId).cookie(intruderSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(patch("/api/v2/tareas/{id}", taskId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Intento de edicion ajena\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v2/tareas/{id}", taskId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v2/subtareas/tarea/{id}", taskId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Subtarea ajena\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v2/subtareas/tarea/{id}", taskId).cookie(intruderSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v2/recordatorios/tarea/{id}", taskId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"programadoPara\":\"2030-01-01T10:00:00Z\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v2/adjuntos/tarea/{id}", taskId).cookie(intruderSession))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v2/adjuntos/{id}/descargar", attachmentId).cookie(intruderSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v2/adjuntos/{id}", attachmentId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v2/etiquetas/{id}", labelId).cookie(intruderSession))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/v2/etiquetas/{id}", labelId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nombre\":\"Robada\",\"colorHex\":\"#000000\"}"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/v2/etiquetas/{id}", labelId)
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(intruderSession, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Intento con etiqueta ajena\",\"etiquetasIds\":[" + labelId + "]}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v2/tareas/{id}", taskId).cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.titulo").value("Tarea privada del propietario"));
        mockMvc.perform(get("/api/v2/adjuntos/{id}/descargar", attachmentId).cookie(ownerSession))
                .andExpect(status().isOk())
                .andExpect(content().string("contenido privado de prueba"));
    }

    @Test
    @DisplayName("sesión ausente, cookie inválida, CSRF incorrecto y rol insuficiente se rechazan")
    void controlesDeSesionYCsrf() throws Exception {
        CsrfData csrf = csrf();
        Cookie session = login(OWNER, csrf);

        mockMvc.perform(get("/api/v2/tareas")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v2/tareas").cookie(new Cookie("gtm_session", "token-invalido")))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Sin CSRF\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", "incorrecto")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"CSRF incorrecto\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v2/admin/health").cookie(session))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("GTM-INT-007: los rechazos de la cadena de seguridad incluyen un código estable")
    void rechazosDeSeguridadConCodigo() throws Exception {
        CsrfData csrf = csrf();
        Cookie session = login(OWNER, csrf);

        mockMvc.perform(get("/api/v2/tareas"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.codigo").value("SESSION_INVALID"));
        mockMvc.perform(get("/api/v2/tareas").cookie(new Cookie("gtm_session", "token-invalido")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SESSION_INVALID"));
        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Sin CSRF\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CSRF_INVALID"));
        mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", "incorrecto")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"CSRF incorrecto\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CSRF_INVALID"));
        mockMvc.perform(get("/api/v2/admin/health").cookie(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("ACCESS_DENIED"));

        // v1 conserva la semántica Bearer (RFC 6750) además del cuerpo con código.
        mockMvc.perform(get("/api/v1/tareas").header("Authorization", "Bearer token-invalido"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Bearer")))
                .andExpect(jsonPath("$.codigo").value("SESSION_INVALID"));
        mockMvc.perform(get("/api/v1/tareas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Bearer")))
                .andExpect(header().string("Sunset", "Tue, 20 Apr 2027 00:00:00 GMT"))
                .andExpect(header().exists("Deprecation"));
        mockMvc.perform(get("/api/v2/tareas"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().doesNotExist("Sunset"));
    }

    @Test
    @DisplayName("la subida rechaza nombre con traversal y contenido que no coincide con el MIME")
    void subidaDeArchivosRechazaEntradasMaliciosas() throws Exception {
        CsrfData csrf = csrf();
        Cookie session = login(OWNER, csrf);
        MvcResult taskResult = mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Archivos negativos\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        long taskId = objectMapper.readTree(taskResult.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        MockMultipartFile traversal = new MockMultipartFile(
                "file", "../malicioso.txt", "text/plain", "texto".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v2/adjuntos/tarea/{id}", taskId)
                        .file(traversal)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isBadRequest());

        MockMultipartFile fakePdf = new MockMultipartFile(
                "file", "falso.pdf", "application/pdf", "no es un pdf".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v2/adjuntos/tarea/{id}", taskId)
                        .file(fakePdf)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isBadRequest());
        assertThat(adjuntoRepository.count()).isZero();
    }

    @Test
    @DisplayName("GTM-INT-006: una edición con versión obsoleta responde 409 con código estable y no sobrescribe")
    void edicionConVersionObsoletaRespondeConflicto() throws Exception {
        CsrfData csrf = csrf();
        Cookie session = login(OWNER, csrf);
        MvcResult creada = mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Tarea versionada\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode tarea = objectMapper.readTree(creada.getResponse().getContentAsString()).path("data");
        long taskId = tarea.path("id").asLong();
        long versionLeida = tarea.path("version").asLong();

        MvcResult primera = mockMvc.perform(patch("/api/v2/tareas/{id}", taskId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Edición de la pestaña A\",\"version\":" + versionLeida + "}"))
                .andExpect(status().isOk())
                .andReturn();
        long versionNueva = objectMapper.readTree(primera.getResponse().getContentAsString())
                .path("data").path("version").asLong();
        assertThat(versionNueva).isGreaterThan(versionLeida);

        mockMvc.perform(patch("/api/v2/tareas/{id}", taskId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Edición obsoleta de la pestaña B\",\"version\":" + versionLeida + "}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.codigo").value("CONCURRENT_MODIFICATION"));

        mockMvc.perform(get("/api/v2/tareas/{id}", taskId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.titulo").value("Edición de la pestaña A"))
                .andExpect(jsonPath("$.codigo").doesNotExist());

        mockMvc.perform(get("/api/v2/tareas/{id}", 999_999L).cookie(session))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("RESOURCE_NOT_FOUND"));
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
