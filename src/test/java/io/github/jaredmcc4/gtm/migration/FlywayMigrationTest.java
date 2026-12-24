package io.github.jaredmcc4.gtm.migration;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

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
    void deberiaAplicarMigracionesFlyway() throws Exception {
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

        assertThat(flyway.info().applied())
                .extracting(info -> info.getVersion().getVersion())
                .contains("1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11", "12");

        try (Connection connection = DriverManager.getConnection(url, username, password);
             Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery(
                    "SELECT enabled, password_hash FROM usuarios WHERE email = 'admin@example.com'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt("enabled")).isZero();
                assertThat(rs.getString("password_hash")).startsWith("disabled$");
            }
            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.statistics "
                            + "WHERE table_schema = DATABASE() AND table_name = 'tareas' "
                            + "AND index_name = 'idx_tareas_usuario_estado_vencimiento'")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).isPositive();
            }
            try (ResultSet rs = statement.executeQuery(
                    // Índice no único cuyas columnas son el comienzo de otro. Equivale a
                    // sys.schema_redundant_indexes, que exige permisos que la aplicación no tiene.
                    "WITH indices AS (SELECT table_name AS tabla, index_name AS nombre, MAX(non_unique) AS repetible, "
                            + "GROUP_CONCAT(column_name ORDER BY seq_in_index) AS columnas "
                            + "FROM information_schema.statistics WHERE table_schema = DATABASE() "
                            + "AND table_name <> 'flyway_schema_history' GROUP BY table_name, index_name) "
                            + "SELECT COUNT(*) FROM indices a JOIN indices b ON a.tabla = b.tabla AND a.nombre <> b.nombre "
                            + "WHERE a.repetible = 1 AND CONCAT(b.columnas, ',') LIKE CONCAT(a.columnas, ',%')")) {
                assertThat(rs.next()).isTrue();
                assertThat(rs.getInt(1)).as("índices redundantes").isZero();
            }
        }
    }

    private static String requireEnv(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Falta la variable de entorno " + name);
        }
        return value;
    }
}
