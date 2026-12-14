package io.github.jaredmcc4.gtm.dto.auth;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class EliminarCuentaRequest {
    @NotBlank
    private String passwordActual;
}
