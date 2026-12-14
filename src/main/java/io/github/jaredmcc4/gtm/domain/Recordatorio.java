package io.github.jaredmcc4.gtm.domain;

import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Recordatorio interno asociado a una tarea. La programación y las marcas de
 * notificación/lectura se almacenan en UTC.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "recordatorios", indexes = {
        @Index(name = "idx_recordatorios_tarea", columnList = "tarea_id"),
        @Index(name = "idx_recordatorios_estado_programado", columnList = "estado, programado_para")
})
public class Recordatorio {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tarea_id", nullable = false)
    private Tarea tarea;

    @NotNull
    @Column(name = "programado_para", nullable = false)
    private LocalDateTime programadoPara;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "estado", nullable = false, length = 20)
    @Builder.Default
    private EstadoRecordatorio estado = EstadoRecordatorio.PENDIENTE;

    @Column(name = "notificado_en")
    private LocalDateTime notificadoEn;

    @Column(name = "leido_en")
    private LocalDateTime leidoEn;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prefijarFechaUtc() {
        if (createdAt == null) {
            createdAt = TiempoUtc.ahora();
        }
    }

    public enum EstadoRecordatorio {
        PENDIENTE,
        NOTIFICADO,
        LEIDO,
        CANCELADO
    }
}
