package io.github.jaredmcc4.gtm.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@AutoConfigureMockMvc
@DisplayName("GTM-QA-008 - contrato OpenAPI v2 compatible y sin datos sensibles")
class OpenApiContractIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("el documento OpenAPI expone los recursos v2 principales sin secretos ni hashes")
    void deberiaPublicarContratoV2SinDatosSensibles() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();
        String content = result.getResponse().getContentAsString();
        JsonNode document = objectMapper.readTree(content);
        assertThat(document.path("openapi").asText()).startsWith("3.");
        JsonNode paths = document.path("paths");

        assertThat(paths.path("/api/v2/auth/login").has("post")).isTrue();
        assertThat(paths.path("/api/v2/auth/registro").has("post")).isTrue();
        assertThat(paths.path("/api/v2/auth/sesion").has("get")).isTrue();
        assertThat(paths.path("/api/v2/tareas").has("get")).isTrue();
        assertThat(paths.path("/api/v2/tareas").has("post")).isTrue();
        assertThat(paths.path("/api/v2/tareas/{id}").has("patch")).isTrue();
        assertThat(paths.path("/api/v2/etiquetas").has("post")).isTrue();
        assertThat(paths.path("/api/v2/subtareas/tarea/{tareaId}").has("post")).isTrue();
        assertThat(paths.path("/api/v2/recordatorios/tarea/{tareaId}").has("post")).isTrue();
        assertThat(paths.path("/api/v2/adjuntos/tarea/{tareaId}").has("post")).isTrue();
        assertThat(paths.path("/api/v2/adjuntos/{adjuntoId}/descargar").has("get")).isTrue();
        assertThat(paths.path("/api/v2/usuarios/perfil").has("put")).isTrue();

        assertThat(document.path("components").path("schemas").has("ApiResponse")).isTrue();
        assertThat(content)
                .doesNotContain("contrasenaHash")
                .doesNotContain("password_hash")
                .doesNotContain("token_hash")
                .doesNotContain("jwt.secret");
    }
}
