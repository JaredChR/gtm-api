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

    @Query("select t.usuario.id from TokenRecuperacion t where t.tokenHash = :hash")
    Optional<Long> propietario(String hash);

    @Modifying
    @Query("""
            update TokenRecuperacion t set t.usedAt = :ahora
            where t.tokenHash = :hash and t.usedAt is null and t.expiresAt > :ahora
            """)
    int consumir(String hash, LocalDateTime ahora);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE TokenRecuperacion t SET t.usedAt = :now WHERE t.usuario.id = :usuarioId AND t.usedAt IS NULL")
    int invalidateActiveByUsuarioId(@Param("usuarioId") Long usuarioId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("DELETE FROM TokenRecuperacion t WHERE t.expiresAt < :limit OR t.usedAt < :limit")
    int deleteExpiredBefore(@Param("limit") LocalDateTime limit);

    @Modifying
    @Query("DELETE FROM TokenRecuperacion x WHERE x.usuario.id = :usuarioId")
    void deleteByUsuarioId(@Param("usuarioId") Long usuarioId);
}
