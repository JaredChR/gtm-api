package io.github.jaredmcc4.gtm.security;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        properties = {
                "app.rate-limit.enabled=true",
                "app.rate-limit.auth-requests=2",
                "app.rate-limit.refresh-requests=4",
                "app.rate-limit.auth-window-seconds=60"
        }
)
@AutoConfigureMockMvc
@DisplayName("SEC-009 - límites de autenticación y correlación")
class RateLimitIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("responde 429 con Retry-After al exceder intentos de login")
    void deberiaLimitarIntentosDeLogin() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v2/auth/csrf")
                        .header("X-Request-Id", "corr-12345678"))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Request-Id", "corr-12345678"))
                .andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        JsonNode body = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        String csrfToken = body.path("data").path("token").asText();

        for (int intento = 0; intento < 2; intento++) {
            mockMvc.perform(post("/api/v2/auth/login")
                            .cookie(csrfCookie)
                            .header("X-XSRF-TOKEN", csrfToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"nadie@example.com\",\"password\":\"Password1!\"}"))
                    .andExpect(status().isUnauthorized());
        }

        MvcResult bloqueado = mockMvc.perform(post("/api/v2/auth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nadie@example.com\",\"password\":\"Password1!\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "60"))
                .andReturn();
        assertThat(bloqueado.getResponse().getContentAsString())
                .contains("Demasiadas solicitudes")
                .contains("\"codigo\":\"RATE_LIMITED\"");
    }

    @Test
    @DisplayName("la renovación tiene su propio cupo: una IP compartida no cierra sesiones ajenas")
    void deberiaLimitarLaRenovacionConCupoPropio() throws Exception {
        MvcResult csrfResult = mockMvc.perform(get("/api/v2/auth/csrf")).andReturn();
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        String csrfToken = objectMapper.readTree(csrfResult.getResponse().getContentAsString())
                .path("data").path("token").asText();

        for (int intento = 0; intento < 4; intento++) {
            mockMvc.perform(post("/api/v2/auth/refresh").cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken))
                    .andExpect(status().isUnauthorized());
        }
        mockMvc.perform(post("/api/v2/auth/refresh").cookie(csrfCookie).header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isTooManyRequests());
    }
}
