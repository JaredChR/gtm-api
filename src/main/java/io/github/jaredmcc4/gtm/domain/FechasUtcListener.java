package io.github.jaredmcc4.gtm.domain;

import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.time.LocalDateTime;

/**
 * Asigna auditoría temporal en UTC independientemente de la zona de la JVM.
 */
public class FechasUtcListener {

    @PrePersist
    void prePersist(Object entidad) {
        LocalDateTime ahora = TiempoUtc.ahora();
        if (entidad instanceof FechasUtcCreacion creada && creada.getCreatedAt() == null) {
            creada.setCreatedAt(ahora);
        }
        if (entidad instanceof FechasUtcActualizacion actualizada && actualizada.getUpdatedAt() == null) {
            actualizada.setUpdatedAt(ahora);
        }
    }

    @PreUpdate
    void preUpdate(Object entidad) {
        if (entidad instanceof FechasUtcActualizacion actualizada) {
            actualizada.setUpdatedAt(TiempoUtc.ahora());
        }
    }
}
