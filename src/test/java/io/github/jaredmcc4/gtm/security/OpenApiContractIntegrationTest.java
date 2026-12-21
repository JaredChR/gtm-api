package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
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

    @Test
    @DisplayName("GTM-INT-008: las respuestas v2 describen su payload real y los errores el sobre ApiResponse")
    void deberiaDescribirPayloadsYErroresReales() throws Exception {
        String content = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode document = objectMapper.readTree(content);
        JsonNode paths = document.path("paths");

        java.util.List<String> genericos = new java.util.ArrayList<>();
        java.util.List<String> erroresMalDocumentados = new java.util.ArrayList<>();
        for (var path : paths.properties()) {
            if (!path.getKey().startsWith("/api/v2/")) {
                continue;
            }
            for (var operation : path.getValue().properties()) {
                String id = operation.getKey().toUpperCase() + " " + path.getKey();
                for (var response : operation.getValue().path("responses").properties()) {
                    JsonNode json = response.getValue().path("content").path("application/json");
                    if (json.isMissingNode()) {
                        json = response.getValue().path("content").path("*/*");
                    }
                    String ref = json.path("schema").path("$ref").asText("");
                    if (response.getKey().startsWith("2") && ref.endsWith("/ApiResponse")) {
                        genericos.add(id + " " + response.getKey());
                    }
                    if (ref.endsWith("/ErrorResponse")) {
                        erroresMalDocumentados.add(id + " " + response.getKey());
                    }
                }
            }
        }
        assertThat(genericos).as("respuestas 2xx de v2 sin tipo de payload").isEmpty();
        assertThat(erroresMalDocumentados).as("errores documentados con un sobre que la API no emite").isEmpty();

        assertThat(okSchema(paths, "/api/v2/tareas/{id}", "get")).isEqualTo("ApiResponseTareaDto");
        assertThat(okSchema(paths, "/api/v2/etiquetas", "get")).isEqualTo("ApiResponseListEtiquetaDto");
        assertThat(okSchema(paths, "/api/v2/subtareas/tarea/{tareaId}", "get")).isEqualTo("ApiResponseListSubtareaDto");
        assertThat(okSchema(paths, "/api/v2/usuarios/perfil", "get")).isEqualTo("ApiResponseUsuarioDto");
        assertThat(document.path("components").path("schemas").path("ApiResponse").path("properties").has("codigo"))
                .isTrue();

        // Jackson serializa los nulos dentro de los DTO: cada propiedad está siempre
        // presente y las columnas opcionales se declaran como anulables.
        JsonNode tarea = document.path("components").path("schemas").path("TareaDto");
        assertThat(textos(tarea.path("required")))
                .contains("id", "titulo", "prioridad", "estado", "descripcion", "fechaVencimiento", "version");
        assertThat(textos(tarea.path("properties").path("descripcion").path("type"))).contains("string", "null");
        assertThat(textos(tarea.path("properties").path("titulo").path("type"))).containsExactly("string");
        JsonNode usuario = document.path("components").path("schemas").path("UsuarioDto");
        assertThat(textos(usuario.path("properties").path("zonaHoraria").path("type"))).contains("null");
        JsonNode recordatorio = document.path("components").path("schemas").path("RecordatorioDto");
        assertThat(textos(recordatorio.path("properties").path("leidoEn").path("type"))).contains("null");
    }

    private static java.util.List<String> textos(JsonNode node) {
        java.util.List<String> valores = new java.util.ArrayList<>();
        if (node.isArray()) {
            node.forEach(value -> valores.add(value.asText()));
        } else if (!node.isMissingNode()) {
            valores.add(node.asText());
        }
        return valores;
    }

    private static String okSchema(JsonNode paths, String path, String method) {
        JsonNode responses = paths.path(path).path(method).path("responses");
        JsonNode ok = responses.has("200") ? responses.path("200") : responses.path("201");
        JsonNode content = ok.path("content");
        JsonNode media = content.has("application/json") ? content.path("application/json") : content.path("*/*");
        return media.path("schema").path("$ref").asText("").replace("#/components/schemas/", "");
    }
}
