package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.TokenRecuperacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface TokenRecuperacionRepository extends JpaRepository<TokenRecuperacion, Long> {

    Optional<TokenRecuperacion> findByTokenHash(String tokenHash);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE TokenRecuperacion t SET t.usedAt = :now WHERE t.usuario.id = :usuarioId AND t.usedAt IS NULL")
    int invalidateActiveByUsuarioId(@Param("usuarioId") Long usuarioId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("DELETE FROM TokenRecuperacion t WHERE t.expiresAt < :limit OR t.usedAt < :limit")
    int deleteExpiredBefore(@Param("limit") LocalDateTime limit);

    void deleteByUsuarioId(Long usuarioId);
}
