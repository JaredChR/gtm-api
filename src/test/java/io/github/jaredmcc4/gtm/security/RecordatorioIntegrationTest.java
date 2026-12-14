package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.RecordatorioService;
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

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@Transactional
@DisplayName("Recordatorios internos v2 - flujo, deduplicación y aislamiento")
class RecordatorioIntegrationTest {

    private static final String EMAIL = "recordatorios@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private RecordatorioRepository recordatorioRepository;
    @Autowired private RecordatorioService recordatorioService;
    @Autowired private PasswordEncoder passwordEncoder;

    private Rol rolUser;

    @BeforeEach
    void setUp() {
        recordatorioRepository.deleteAll();
        tareaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
        rolUser = rolRepository.save(Rol.builder().nombreRol("USER").build());
        usuarioRepository.save(Usuario.builder()
                .email(EMAIL)
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Estudiante")
                .activo(true)
                .roles(Set.of(rolUser))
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

    private Cookie login(String email, String password, CsrfData csrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getCookie("gtm_session");
    }

    private long crearTarea(Cookie session, CsrfData csrf) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v2/tareas")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"titulo\":\"Preparar exposición\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("id").asLong();
    }

    @Test
    @DisplayName("crea, notifica una vez, marca leído, elimina y rechaza tareas cerradas")
    void flujoCompletoDeRecordatorio() throws Exception {
        CsrfData csrf = csrf();
        Cookie session = login(EMAIL, PASSWORD, csrf);
        long tareaId = crearTarea(session, csrf);
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusHours(1).withNano(0);

        MvcResult creado = mockMvc.perform(post("/api/v2/recordatorios/tarea/" + tareaId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("programadoPara", futuro))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.estado").value("PENDIENTE"))
                .andReturn();
        long recordatorioId = objectMapper.readTree(creado.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        mockMvc.perform(get("/api/v2/recordatorios/tarea/" + tareaId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mockMvc.perform(get("/api/v2/recordatorios").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        Recordatorio entidad = recordatorioRepository.findById(recordatorioId).orElseThrow();
        entidad.setProgramadoPara(LocalDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        recordatorioRepository.saveAndFlush(entidad);
        assertThat(recordatorioService.procesarPendientes()).isEqualTo(1);
        assertThat(recordatorioService.procesarPendientes()).isZero();

        mockMvc.perform(get("/api/v2/recordatorios/tarea/" + tareaId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].estado").value("NOTIFICADO"))
                .andExpect(jsonPath("$.data[0].notificadoEn").exists());

        mockMvc.perform(patch("/api/v2/recordatorios/" + recordatorioId + "/leer")
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.estado").value("LEIDO"))
                .andExpect(jsonPath("$.data.leidoEn").exists());

        // Cerrar la tarea impide nuevos recordatorios.
        mockMvc.perform(patch("/api/v2/tareas/" + tareaId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"COMPLETADA\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v2/recordatorios/tarea/" + tareaId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "programadoPara", futuro.plusHours(1)))))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/v2/recordatorios/" + recordatorioId)
                        .cookie(session, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v2/recordatorios").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    @DisplayName("otra cuenta no puede listar, leer ni eliminar recordatorios ajenos")
    void aislamientoEntreCuentas() throws Exception {
        CsrfData csrf = csrf();
        Cookie session1 = login(EMAIL, PASSWORD, csrf);
        long tareaId = crearTarea(session1, csrf);
        LocalDateTime futuro = LocalDateTime.now(ZoneOffset.UTC).plusHours(2).withNano(0);

        MvcResult creado = mockMvc.perform(post("/api/v2/recordatorios/tarea/" + tareaId)
                        .cookie(session1, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("programadoPara", futuro))))
                .andExpect(status().isCreated())
                .andReturn();
        long recordatorioId = objectMapper.readTree(creado.getResponse().getContentAsString())
                .path("data").path("id").asLong();

        usuarioRepository.save(Usuario.builder()
                .email("otra@example.com")
                .contrasenaHash(passwordEncoder.encode(PASSWORD))
                .nombreUsuario("Otra")
                .activo(true)
                .roles(Set.of(rolUser))
                .build());
        Cookie session2 = login("otra@example.com", PASSWORD, csrf);

        mockMvc.perform(get("/api/v2/recordatorios").cookie(session2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
        mockMvc.perform(patch("/api/v2/recordatorios/" + recordatorioId + "/leer")
                        .cookie(session2, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v2/recordatorios/" + recordatorioId)
                        .cookie(session2, csrf.cookie())
                        .header("X-XSRF-TOKEN", csrf.token()))
                .andExpect(status().isNotFound());
    }

    private record CsrfData(Cookie cookie, String token) {
    }
}
