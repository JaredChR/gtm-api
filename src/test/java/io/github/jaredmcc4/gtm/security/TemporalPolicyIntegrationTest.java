package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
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

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("GTM-DB-004 - política temporal UTC y fechas entre zonas horarias")
class TemporalPolicyIntegrationTest {

    private static final String EMAIL = "tiempo@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private Cookie sesion;
    private CsrfData csrf;

    @BeforeEach
    void setUp() throws Exception {
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        Rol userRole = rolRepository.save(Rol.builder().nombreRol("USER").build());
        usuarioRepository.save(Usuario.builder()
                .email(EMAIL)
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Tiempo")
                .zonaHoraria("Asia/Tokyo")
                .activo(true)
                .roles(Set.of(userRole))
                .build());
        csrf = csrf();
        MvcResult login = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", EMAIL, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        sesion = login.getResponse().getCookie("gtm_session");
    }

    private CsrfData csrf() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new CsrfData(result.getResponse().getCookie("XSRF-TOKEN"),
                body.path("data").path("token").asText());
    }

    private MvcResult crearTarea(String body) throws Exception {
        return mockMvc.perform(post("/api/v2/tareas")
                        .cookie(sesion, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
    }

    @Test
    @DisplayName("normaliza offsets de entrada y serializa tareas/recordatorios con Z")
    void deberiaNormalizarFechasEntreZonas() throws Exception {
        LocalDateTime futuro = TiempoUtc.ahora().plusDays(3).withNano(0);
        String fechaConOffset = futuro.minusHours(6).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "-06:00";

        MvcResult creada = crearTarea(objectMapper.writeValueAsString(Map.of(
                "titulo", "Examen con zona horaria",
                "fechaVencimiento", fechaConOffset)));
        String esperadoUtc = TiempoUtc.formatoIso(futuro);
        assertThat(objectMapper.readTree(creada.getResponse().getContentAsString())
                .path("data").path("fechaVencimiento").asText())
                .isEqualTo(esperadoUtc);
        long tareaId = objectMapper.readTree(creada.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        // +09:00 (Tokio) del día siguiente a las 19:00 equivale a 10:00 UTC.
        mockMvc.perform(patch("/api/v2/tareas/" + tareaId)
                        .cookie(sesion, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fechaVencimiento\":\"2026-12-21T19:00:00+09:00\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.fechaVencimiento").value("2026-12-21T10:00:00Z"));

        // Rango local Costa Rica (-06:00) que contiene las 10:00 UTC del día 21.
        mockMvc.perform(get("/api/v2/tareas/calendario")
                        .cookie(sesion)
                        .param("desde", "2026-12-21T00:00:00-06:00")
                        .param("hasta", "2026-12-21T23:59:59-06:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].fechaVencimiento").value("2026-12-21T10:00:00Z"));

        // Un rango UTC que empieza después de las 10:00 no la incluye.
        mockMvc.perform(get("/api/v2/tareas/calendario")
                        .cookie(sesion)
                        .param("desde", "2026-12-21T10:00:01Z")
                        .param("hasta", "2026-12-21T23:59:59Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));

        mockMvc.perform(post("/api/v2/recordatorios/tarea/" + tareaId)
                        .cookie(sesion, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "programadoPara", futuro.plusHours(2).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME) + "+09:00"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.programadoPara")
                        .value(TiempoUtc.formatoIso(futuro.minusHours(7))));
    }

    @Test
    @DisplayName("timestamps generados por JPA son UTC aunque la JVM use otra zona")
    void deberiaGenerarTimestampsUtcConZonaJvmDistinta() throws Exception {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            Instant antes = Instant.now().minusSeconds(5);
            MvcResult creada = crearTarea("{\"titulo\":\"Timestamp UTC\"}");
            String createdAt = objectMapper.readTree(creada.getResponse().getContentAsString())
                    .path("data").path("createdAt").asText();
            Instant despues = Instant.now().plusSeconds(5);
            assertThat(createdAt).endsWith("Z");
            assertThat(Instant.parse(createdAt)).isBetween(antes, despues);
        } finally {
            TimeZone.setDefault(original);
        }
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
