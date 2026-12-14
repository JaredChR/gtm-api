package io.github.jaredmcc4.gtm.services;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Ejecuta periódicamente el procesamiento de recordatorios internos vencidos.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.reminders.enabled", havingValue = "true", matchIfMissing = true)
public class RecordatorioScheduler {

    private final RecordatorioService recordatorioService;

    @Scheduled(
            fixedDelayString = "${app.reminders.poll-interval-ms:60000}",
            initialDelayString = "${app.reminders.initial-delay-ms:30000}"
    )
    public void procesar() {
        recordatorioService.procesarPendientes();
    }
}
