package io.github.jaredmcc4.gtm.domain;

import io.github.jaredmcc4.gtm.util.TiempoUtc;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Token opaco de recuperación de contraseña. Solo se persiste su hash SHA-256.
 */
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor
@Builder
@EqualsAndHashCode(onlyExplicitlyIncluded = true)
@Entity
@Table(name = "password_reset_tokens", indexes = {
        @Index(name = "idx_prt_usuario", columnList = "usuario_id"),
        @Index(name = "idx_prt_expira", columnList = "expires_at")
})
public class TokenRecuperacion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @EqualsAndHashCode.Include
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(name = "token_hash", nullable = false, unique = true, length = 64)
    private String tokenHash;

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
