package io.github.jaredmcc4.gtm.domain;

import java.time.LocalDateTime;

/**
 * Contrato interno para entidades con marca de creación UTC.
 */
public interface FechasUtcCreacion {

    LocalDateTime getCreatedAt();

    void setCreatedAt(LocalDateTime createdAt);
}
