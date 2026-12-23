package io.github.jaredmcc4.gtm.services;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("RateLimiterService - ventana deslizante")
class RateLimiterServiceTest {

    @Test
    @DisplayName("permite hasta el máximo configurado por clave y bloquea el exceso")
    void deberiaLimitarPorClave() {
        RateLimiterService service = new RateLimiterService();
        ReflectionTestUtils.setField(service, "maxPeticiones", 2);
        ReflectionTestUtils.setField(service, "ventanaSegundos", 60L);

        assertThat(service.permitir("ip|/api/v2/auth/login")).isTrue();
        assertThat(service.permitir("ip|/api/v2/auth/login")).isTrue();
        assertThat(service.permitir("ip|/api/v2/auth/login")).isFalse();
        assertThat(service.permitir("otra-ip|/api/v2/auth/login")).isTrue();
        assertThat(service.permitir("escritura|ana", 1)).isTrue();
        assertThat(service.permitir("escritura|ana", 1)).isFalse();
    }
}
