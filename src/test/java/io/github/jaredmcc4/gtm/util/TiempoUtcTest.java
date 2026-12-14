package io.github.jaredmcc4.gtm.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TiempoUtc - política temporal global")
class TiempoUtcTest {

    @Test
    @DisplayName("convierte Z y offsets de distintas zonas al mismo instante UTC")
    void deberiaNormalizarOffsetsAUtc() {
        LocalDateTime utc = LocalDateTime.of(2026, 12, 20, 10, 0);
        assertThat(TiempoUtc.parsear("2026-12-20T10:00:00Z")).isEqualTo(utc);
        assertThat(TiempoUtc.parsear("2026-12-20T04:00:00-06:00")).isEqualTo(utc);
        assertThat(TiempoUtc.parsear("2026-12-20T19:00:00+09:00")).isEqualTo(utc);
        // DST de Nueva York en julio (-04:00)
        assertThat(TiempoUtc.parsear("2026-07-01T08:00:00-04:00"))
                .isEqualTo(LocalDateTime.of(2026, 7, 1, 12, 0));
    }

    @Test
    @DisplayName("interpreta valores naive históricos como UTC y serializa con Z")
    void deberiaFormatearYLeerNaiveComoUtc() {
        LocalDateTime valor = LocalDateTime.of(2026, 12, 20, 10, 15, 30);
        assertThat(TiempoUtc.formatoIso(valor)).isEqualTo("2026-12-20T10:15:30Z");
        assertThat(TiempoUtc.parsear("2026-12-20T10:15:30")).isEqualTo(valor);
        assertThat(TiempoUtc.formatoIso(null)).isNull();
        assertThat(TiempoUtc.parsear("2026-12-20T10:15:30.250Z"))
                .isEqualTo(LocalDateTime.of(2026, 12, 20, 10, 15, 30, 250_000_000));
    }

    @Test
    @DisplayName("rechaza formatos inválidos con mensaje sanitizado")
    void deberiaRechazarFormatoInvalido() {
        assertThatThrownBy(() -> TiempoUtc.parsear("20/12/2026 10:00"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ISO-8601");
        assertThatThrownBy(() -> TiempoUtc.parsear("  "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("ahora() es independiente de la zona horaria por defecto de la JVM")
    void deberiaSerIndependienteDeZonaJvm() {
        TimeZone original = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
            LocalDateTime ahora = TiempoUtc.ahora();
            assertThat(TiempoUtc.aInstant(ahora))
                    .isBetween(java.time.Instant.now().minusSeconds(5),
                            java.time.Instant.now().plusSeconds(5));
            assertThat(TiempoUtc.parsear(TiempoUtc.formatoIso(ahora))).isEqualTo(ahora);
        } finally {
            TimeZone.setDefault(original);
        }
    }
}
