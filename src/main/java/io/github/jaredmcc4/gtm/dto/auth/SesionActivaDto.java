package io.github.jaredmcc4.gtm.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Representación pública de una sesión activa. Nunca incluye el token ni su hash.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Sesión activa del usuario autenticado",
        requiredProperties = {"id", "creadaEn", "expiraEn", "actual"})
public class SesionActivaDto {
    @Schema(description = "Identificador público de la sesión", example = "12")
    private Long id;
    @Schema(description = "Fecha de creación en UTC", example = "2026-12-14T15:00:00")
    private LocalDateTime creadaEn;
    @Schema(description = "Fecha de expiración en UTC", example = "2027-01-13T15:00:00")
    private LocalDateTime expiraEn;
    @Schema(description = "Indica si corresponde a la sesión actual", example = "true")
    private boolean actual;
}
