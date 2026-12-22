package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ADR-0012: el refresh revocado sigue siendo necesario para detectar reutilización. */
@Service
@RequiredArgsConstructor
public class LimpiezaCredenciales {
    private final RefreshTokenRepository refresh;
    private final TokenRecuperacionRepository enlaces;
    private final EstadoOAuthRepository estados;

    @Scheduled(cron = "${app.retention.cron:0 30 3 * * *}", zone = "UTC")
    @Transactional
    public void limpiar() {
        var limite = TiempoUtc.ahora().minusDays(1);
        refresh.deleteExpiredTokens(limite);
        enlaces.deleteExpiredBefore(limite);
        estados.deleteExpiredBefore(limite);
    }
}
