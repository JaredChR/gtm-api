package io.github.jaredmcc4.gtm.dto.admin;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Estado agregado y sanitizado del backend para administradores.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Estado sanitizado del backend")
public class AdminHealthDto {
    @Schema(example = "UP")
    private String status;
    @Schema(description = "Instante UTC de la consulta")
    private LocalDateTime checkedAt;
    @Schema(description = "Estado por componente sin detalles sensibles")
    private Map<String, String> components;
}
