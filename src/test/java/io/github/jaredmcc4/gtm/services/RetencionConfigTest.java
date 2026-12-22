package io.github.jaredmcc4.gtm.services;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.PropertiesPropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class RetencionConfigTest {
    @Test
    void admiteCronYDesactivacionDesdeArchivoDePropiedades() throws IOException {
        var env = new MockEnvironment();
        var app = PropertiesLoaderUtils.loadProperties(new FileSystemResource("src/main/resources/application.properties"));
        var ejemplo = PropertiesLoaderUtils.loadProperties(new FileSystemResource(".env.example"));
        env.getPropertySources().addLast(new PropertiesPropertySource("app", app));
        env.getPropertySources().addLast(new PropertiesPropertySource("ejemplo", ejemplo));
        assertThat(CronExpression.isValidExpression(env.getProperty("app.retention.cron"))).isTrue();
        ejemplo.setProperty("APP_RETENTION_CRON", "-");
        assertThat(env.getProperty("app.retention.cron")).isEqualTo("-");
    }
}
