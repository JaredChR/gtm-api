package io.github.jaredmcc4.gtm.dto.recordatorio;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Representación HTTP de un recordatorio interno.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class RecordatorioDto {
    @Schema(example = "1")
    private Long id;
    @Schema(example = "10")
    private Long tareaId;
    @Schema(description = "Programación en UTC", example = "2026-12-20T15:00:00")
    private LocalDateTime programadoPara;
    @Schema(example = "PENDIENTE")
    private Recordatorio.EstadoRecordatorio estado;
    private LocalDateTime notificadoEn;
    private LocalDateTime leidoEn;
    private LocalDateTime createdAt;
}
