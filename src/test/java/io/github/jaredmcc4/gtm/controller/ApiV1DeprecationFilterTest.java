package io.github.jaredmcc4.gtm.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("ApiV1DeprecationFilter - calendario de retirada de v1 (ADR-0010)")
class ApiV1DeprecationFilterTest {

    private final ApiV1DeprecationFilter filter = new ApiV1DeprecationFilter();

    @Test
    @DisplayName("anuncia deprecación y retirada en /api/v1/**")
    void deberiaAnunciarRetiradaEnV1() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tareas");
        request.setServletPath("/api/v1/tareas");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        // 2026-12-21T00:00:00Z como fecha estructurada (RFC 9745).
        assertThat(response.getHeader("Deprecation")).isEqualTo("@1797811200");
        // 2027-04-20T00:00:00Z como fecha HTTP (RFC 8594).
        assertThat(response.getHeader("Sunset")).isEqualTo("Tue, 20 Apr 2027 00:00:00 GMT");
        assertThat(response.getHeader("Link"))
                .contains("rel=\"deprecation\"")
                .contains("v1-migration.md");
    }

    @Test
    @DisplayName("no añade cabeceras a v2 ni a otras rutas")
    void noDeberiaTocarV2() throws Exception {
        for (String ruta : new String[]{"/api/v2/tareas", "/actuator/health", "/api/v10/tareas"}) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", ruta);
            request.setServletPath(ruta);
            MockHttpServletResponse response = new MockHttpServletResponse();

            filter.doFilter(request, response, (req, res) -> { });

            assertThat(response.getHeader("Deprecation")).as(ruta).isNull();
            assertThat(response.getHeader("Sunset")).as(ruta).isNull();
        }
    }

    @Test
    @DisplayName("las cabeceras se envían también cuando la petición falla")
    void deberiaEnviarCabecerasAntesDeLaCadena() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/tareas");
        request.setServletPath("/api/v1/tareas");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
            assertThat(((MockHttpServletResponse) res).getHeader("Sunset")).isNotNull();
            ((MockHttpServletResponse) res).setStatus(401);
        });

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("Deprecation")).isNotNull();
    }
}
