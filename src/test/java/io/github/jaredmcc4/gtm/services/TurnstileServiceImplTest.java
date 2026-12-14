package io.github.jaredmcc4.gtm.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TurnstileService - configuración segura")
class TurnstileServiceImplTest {

    private TurnstileServiceImpl service(boolean enabled, String secret) {
        TurnstileServiceImpl service = new TurnstileServiceImpl(RestClient.builder());
        ReflectionTestUtils.setField(service, "enabled", enabled);
        ReflectionTestUtils.setField(service, "secretKey", secret);
        return service;
    }

    @Test
    void debeFallarAlIniciarSiEstaHabilitadoSinSecreto() {
        assertThatThrownBy(() -> service(true, "").validarConfiguracion())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("turnstile.secret-key");
    }

    @Test
    void debePermitirDesactivacionExplicitaEnPruebas() {
        TurnstileServiceImpl service = service(false, "");
        service.validarConfiguracion();
        assertThat(service.verificarToken("", null)).isTrue();
    }

    @Test
    void debeRechazarTokenVacioCuandoEstaHabilitado() {
        TurnstileServiceImpl service = service(true, "test-secret");
        assertThatThrownBy(() -> service.verificarToken("  ", "127.0.0.1"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("requerido");
    }
}
