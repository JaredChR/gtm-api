package io.github.jaredmcc4.gtm.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.concurrent.TimeUnit;

/**
 * Cliente HTTP saliente con timeouts acotados para Turnstile y OAuth.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    public RestClient.Builder restClientBuilder(
            @Value("${app.http.connect-timeout-seconds:5}") long connectTimeoutSeconds,
            @Value("${app.http.read-timeout-seconds:10}") long readTimeoutSeconds) {
        if (connectTimeoutSeconds < 1 || connectTimeoutSeconds > 60
                || readTimeoutSeconds < 1 || readTimeoutSeconds > 120) {
            throw new IllegalArgumentException("Los timeouts HTTP están fuera de rango.");
        }
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) TimeUnit.SECONDS.toMillis(connectTimeoutSeconds));
        factory.setReadTimeout((int) TimeUnit.SECONDS.toMillis(readTimeoutSeconds));
        return RestClient.builder().requestFactory(factory);
    }
}
