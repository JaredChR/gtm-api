package io.github.jaredmcc4.gtm.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * URL de autorización del proveedor generada por el servidor con state y PKCE.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Inicio de flujo OAuth gestionado por el servidor")
public class OAuthStartResponse {

    @Schema(example = "google")
    private String provider;

    @Schema(description = "URL de autorización del proveedor con state y code_challenge")
    private String authorizationUrl;
}
