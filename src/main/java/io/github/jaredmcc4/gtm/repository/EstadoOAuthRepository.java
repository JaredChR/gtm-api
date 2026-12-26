package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.EstadoOAuth;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EstadoOAuthRepository extends JpaRepository<EstadoOAuth, Long> {

    Optional<EstadoOAuth> findByStateHash(String stateHash);

    /**
     * Consume el estado de forma atómica; devuelve 0 si ya fue usado.
     */
    @Modifying(clearAutomatically = true)
    @Query("UPDATE EstadoOAuth e SET e.usedAt = :ahora WHERE e.id = :id AND e.usedAt IS NULL")
    int marcarUsado(@Param("id") Long id, @Param("ahora") LocalDateTime ahora);

    @Modifying
    @Query("DELETE FROM EstadoOAuth e WHERE e.expiresAt < :limite")
    int deleteExpiredBefore(@Param("limite") LocalDateTime limite);

    @Modifying
    @Query("DELETE FROM EstadoOAuth x WHERE x.linkUsuarioId = :usuarioId")
    void deleteByLinkUsuarioId(@Param("usuarioId") Long usuarioId);
}
