package io.github.jaredmcc4.gtm.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Flyway Migrations - MySQL Integration Tests")
class FlywayMigrationTest {

    /**
     * Se ejecuta solo cuando existe una base MySQL de pruebas configurada.
     * Las variables TEST_DB_* las suministra el entorno local o CI, nunca un
     * archivo versionado con credenciales.
     */
    @Test
    @DisplayName("Deberia aplicar las migraciones de Flyway en MySQL")
    @EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = ".*mysql.*")
    void deberiaAplicarMigracionesFlyway() {
        String url = requireEnv("TEST_DB_URL");
        String username = requireEnv("TEST_DB_USERNAME");
        String password = requireEnv("TEST_DB_PASSWORD");
        String locations = System.getenv().getOrDefault("TEST_DB_FLYWAY_LOCATIONS", "classpath:db/migration");

        Flyway flyway = Flyway.configure()
                .dataSource(url, username, password)
                .locations(locations.split(","))
                .baselineOnMigrate(false)
                .cleanDisabled(true)
                .load();

        flyway.migrate();

        assertThat(flyway.info().applied()).isNotEmpty();
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta la variable de entorno " + name);
        }
        return value;
    }
}
