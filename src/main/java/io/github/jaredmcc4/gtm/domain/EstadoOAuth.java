package io.github.jaredmcc4.gtm.domain;

import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Estado de autorización OAuth de un solo uso: guarda hashes de state y
 * binding de navegador, el verificador PKCE y el redirect URI autorizado.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "oauth_authorization_states", indexes = {
        @Index(name = "idx_oauthstate_expira", columnList = "expires_at")
})
public class EstadoOAuth {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @NotBlank
    @Column(name = "state_hash", nullable = false, unique = true, length = 64)
    private String stateHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private OAuthProvider provider;

    @NotBlank
    @Column(name = "code_verifier", nullable = false, length = 128)
    private String codeVerifier;

    @NotBlank
    @Column(name = "redirect_uri", nullable = false, length = 500)
    private String redirectUri;

    @NotBlank
    @Column(name = "browser_binding_hash", nullable = false, length = 64)
    private String browserBindingHash;

    @Column(name = "link_usuario_id")
    private Long linkUsuarioId;

    @NotNull
    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "used_at")
    private LocalDateTime usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prefijarFechaUtc() {
        if (createdAt == null) {
            createdAt = TiempoUtc.ahora();
        }
    }
}
