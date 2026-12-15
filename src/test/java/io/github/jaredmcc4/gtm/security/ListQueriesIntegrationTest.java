package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import jakarta.persistence.EntityManagerFactory;
import jakarta.servlet.http.Cookie;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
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
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@DisplayName("GTM-QA-005 - consultas acotadas en listado paginado")
class ListQueriesIntegrationTest {

    private static final String EMAIL = "queries@example.com";
    private static final String PASSWORD = "PasswordSegura1!";

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private TareaRepository tareaRepository;
    @Autowired private EtiquetaRepository etiquetaRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private EntityManagerFactory entityManagerFactory;
    @Autowired private PlatformTransactionManager transactionManager;

    @BeforeEach
    void setUp() {
        cleanUp();
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.executeWithoutResult(status -> {
            Rol rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
            Usuario usuario = usuarioRepository.save(Usuario.builder()
                    .email(EMAIL)
                    .contrasenaHash(passwordEncoder.encode(PASSWORD))
                    .nombreUsuario("Queries")
                    .zonaHoraria("America/Costa_Rica")
                    .activo(true)
                    .roles(Set.of(rol))
                    .build());
            Etiqueta etiqueta = etiquetaRepository.save(Etiqueta.builder()
                    .usuario(usuario)
                    .nombre("Materia")
                    .colorHex("#24547A")
                    .build());
            for (int index = 0; index < 30; index += 1) {
                Tarea tarea = Tarea.builder()
                        .usuario(usuario)
                        .titulo("Tarea de consulta " + index)
                        .build();
                if (index % 2 == 0) {
                    tarea.setEtiquetas(Set.of(etiqueta));
                }
                tareaRepository.save(tarea);
            }
        });
    }

    @AfterEach
    void tearDown() {
        cleanUp();
    }

    private void cleanUp() {
        refreshTokenRepository.deleteAll();
        tareaRepository.deleteAll();
        etiquetaRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    private Cookie login() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v2/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        JsonNode csrfBody = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        MvcResult loginResult = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfBody.path("data").path("token").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", EMAIL, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn();
        return loginResult.getResponse().getCookie("gtm_session");
    }

    @Test
    @DisplayName("el listado paginado con etiquetas usa un número acotado de sentencias SQL")
    void listadoPaginaEtiquetasEnLotes() throws Exception {
        Cookie session = login();
        SessionFactory sessionFactory = entityManagerFactory.unwrap(SessionFactory.class);
        Statistics statistics = sessionFactory.getStatistics();
        statistics.setStatisticsEnabled(true);
        statistics.clear();

        mockMvc.perform(get("/api/v2/tareas")
                        .cookie(session)
                        .param("page", "0")
                        .param("size", "20")
                        .param("sortBy", "createdAt")
                        .param("direction", "DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content.length()").value(20))
                .andExpect(jsonPath("$.data.content[0].etiquetas").isArray());

        long statements = statistics.getPrepareStatementCount();
        assertThat(statements)
                .as("sentencias preparadas para 20 tareas con etiquetas")
                .isLessThanOrEqualTo(6L);
    }
}
