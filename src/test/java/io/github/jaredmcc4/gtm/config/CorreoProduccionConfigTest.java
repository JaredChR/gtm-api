package io.github.jaredmcc4.gtm.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.mail.autoconfigure.MailSenderAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

class CorreoProduccionConfigTest {
    @Test
    void activaStarttlsParaElPerfilProductivo() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withPropertyValues("spring.profiles.active=prod",
                        "spring.mail.host=smtp.example.invalid",
                        "MAIL_USERNAME=test",
                        "MAIL_PASSWORD=test",
                        "MAIL_SMTP_AUTH=true",
                        "MAIL_SMTP_STARTTLS=true",
                        "MAIL_SMTP_STARTTLS_REQUIRED=true")
                .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class))
                .run(context -> {
                    var sender = context.getBean(JavaMailSenderImpl.class);
                    assertThat(sender.getJavaMailProperties())
                            .containsEntry("mail.smtp.auth", "true")
                            .containsEntry("mail.smtp.starttls.enable", "true")
                            .containsEntry("mail.smtp.starttls.required", "true");
                });
    }
}
