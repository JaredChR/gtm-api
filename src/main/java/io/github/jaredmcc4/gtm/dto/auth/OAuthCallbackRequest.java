package io.github.jaredmcc4.gtm.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Código de autorización y state devueltos por el proveedor al callback.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Callback OAuth con código y state")
public class OAuthCallbackRequest {

    @NotBlank(message = "El código de autorización es obligatorio.")
    @Size(max = 2048)
    @Schema(description = "Authorization code del proveedor")
    private String code;

    @NotBlank(message = "El state OAuth es obligatorio.")
    @Size(max = 256)
    @Schema(description = "State generado por el servidor")
    private String state;
}
