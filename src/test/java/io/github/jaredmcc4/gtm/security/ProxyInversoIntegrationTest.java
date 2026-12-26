package io.github.jaredmcc4.gtm.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** Con Tomcat real: MockMvc no pasa por la resolución de la IP del cliente. */
@SpringBootTest(
        classes = io.github.jaredmcc4.gtm.GtmApiApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"app.rate-limit.enabled=true", "app.rate-limit.auth-requests=2"}
)
@DisplayName("Límite por IP detrás del proxy, con la configuración de producción")
class ProxyInversoIntegrationTest {

    @LocalServerPort
    private int puerto;

    @DynamicPropertySource
    static void estrategiaDeProduccion(DynamicPropertyRegistry registro) throws Exception {
        String valor = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application-prod.properties"))
                .getProperty("server.forward-headers-strategy");
        registro.add("server.forward-headers-strategy", () -> valor);
    }

    @Test
    @DisplayName("la cabecera Forwarded del cliente no estrena cupo; otra IP reenviada por el proxy sí")
    void forwardedNoEvadeElLimite() throws Exception {
        assertThat(iniciarOAuth("203.0.113.9", "for=198.51.100.1")).isNotEqualTo(429);
        assertThat(iniciarOAuth("203.0.113.9", "for=198.51.100.2")).isNotEqualTo(429);
        assertThat(iniciarOAuth("203.0.113.9", "for=198.51.100.3")).isEqualTo(429);
        assertThat(iniciarOAuth("203.0.113.10", "for=198.51.100.3")).isNotEqualTo(429);
    }

    private int iniciarOAuth(String ip, String forwarded) throws Exception {
        try (HttpClient cliente = HttpClient.newHttpClient()) {
            return cliente.send(HttpRequest.newBuilder(
                            URI.create("http://localhost:" + puerto + "/api/v2/auth/oauth/google/start"))
                    .header("X-Forwarded-For", ip).header("Forwarded", forwarded).build(),
                    HttpResponse.BodyHandlers.discarding()).statusCode();
        }
    }
}