package io.github.jaredmcc4.gtm.domain;

import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Vínculo estable entre una cuenta local y una identidad externa
 * (proveedor + identificador inmutable del proveedor).
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "identidades_oauth", uniqueConstraints = {
        @UniqueConstraint(name = "uk_idoauth_provider_subject", columnNames = {"provider", "provider_subject"}),
        @UniqueConstraint(name = "uk_idoauth_usuario_provider", columnNames = {"usuario_id", "provider"})
})
public class IdentidadOAuth {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private OAuthProvider provider;

    @NotBlank
    @Column(name = "provider_subject", nullable = false, length = 191)
    private String providerSubject;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void prefijarFechaUtc() {
        if (createdAt == null) {
            createdAt = TiempoUtc.ahora();
        }
    }
}
