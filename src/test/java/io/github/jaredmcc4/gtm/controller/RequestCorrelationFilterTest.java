package io.github.jaredmcc4.gtm.controller;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RequestCorrelationFilter - trazabilidad sin datos sensibles")
class RequestCorrelationFilterTest {

    @Test
    @DisplayName("propaga un identificador válido y limpia MDC al finalizar")
    void deberiaPropagarYLimpiar() throws Exception {
        RequestCorrelationFilter filter = new RequestCorrelationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v2/tareas");
        request.addHeader(RequestCorrelationFilter.HEADER, "req-12345678");
        MockHttpServletResponse response = new MockHttpServletResponse();
        AtomicReference<String> dentro = new AtomicReference<>();
        FilterChain chain = (req, res) -> dentro.set(MDC.get(RequestCorrelationFilter.MDC_KEY));

        filter.doFilter(request, response, chain);

        assertThat(dentro.get()).isEqualTo("req-12345678");
        assertThat(response.getHeader(RequestCorrelationFilter.HEADER)).isEqualTo("req-12345678");
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("reemplaza identificadores con formato inválido")
    void deberiaReemplazarInvalido() throws Exception {
        RequestCorrelationFilter filter = new RequestCorrelationFilter();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v2/tareas");
        request.addHeader(RequestCorrelationFilter.HEADER, "con espacios\ninyectados");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> { });

        assertThat(response.getHeader(RequestCorrelationFilter.HEADER))
                .isNotBlank()
                .doesNotContain(" ");
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }
}
