package io.github.jaredmcc4.gtm.dto.recordatorio;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Solicitud de creación de recordatorio; la fecha se expresa en UTC ISO-8601.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CrearRecordatorioRequest {

    @NotNull(message = "La fecha y hora del recordatorio es obligatoria.")
    @Schema(description = "Fecha y hora UTC del recordatorio", example = "2026-12-20T15:00:00")
    private LocalDateTime programadoPara;
}
