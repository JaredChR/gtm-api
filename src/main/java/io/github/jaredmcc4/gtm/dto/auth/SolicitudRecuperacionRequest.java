package io.github.jaredmcc4.gtm.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class SolicitudRecuperacionRequest {
    @NotBlank
    @Email
    private String email;
}
