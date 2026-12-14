package io.github.jaredmcc4.gtm.controller;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.mapper.UsuarioMapper;
import io.github.jaredmcc4.gtm.services.AuthService;
import io.github.jaredmcc4.gtm.services.SocialAuthService;
import io.github.jaredmcc4.gtm.services.TurnstileService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SEC-009 - logs de autenticación sin PII ni credenciales")
class LogSanitizationTest {

    @Mock private AuthService authService;
    @Mock private SocialAuthService socialAuthService;
    @Mock private TurnstileService turnstileService;
    @Mock private UsuarioMapper usuarioMapper;

    @Test
    @DisplayName("login no registra el email ni la contraseña")
    void loginNoRegistraEmailNiPassword() {
        Logger logger = (Logger) LoggerFactory.getLogger(AuthController.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            when(authService.autenticarUsuario(org.mockito.ArgumentMatchers.any())).thenReturn(null);
            AuthController controller = new AuthController(authService, socialAuthService, turnstileService, usuarioMapper);
            controller.login(LoginRequest.builder()
                    .email("persona.sensible@example.com")
                    .password("ClaveSuperSecreta1!")
                    .build());

            assertThat(appender.list).isNotEmpty();
            assertThat(appender.list)
                    .allSatisfy(event -> assertThat(event.getFormattedMessage())
                            .doesNotContain("persona.sensible@example.com")
                            .doesNotContain("ClaveSuperSecreta1!"));
        } finally {
            logger.detachAppender(appender);
        }
    }
}
