package io.github.jaredmcc4.gtm.domain;

import java.time.LocalDateTime;

/**
 * Contrato interno para entidades con marcas de creación y actualización UTC.
 */
public interface FechasUtcActualizacion extends FechasUtcCreacion {

    LocalDateTime getUpdatedAt();

    void setUpdatedAt(LocalDateTime updatedAt);
}
