package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Acceso a tokens de refresco persistidos, permitiendo busquedas y limpiezas programadas.
 */
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    @Query("select t.usuario.id from RefreshToken t where t.token = :hash")
    Optional<Long> propietario(String hash);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<RefreshToken> findForUpdateByToken(String token);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select t from RefreshToken t where t.usuario.id = :id and t.revoked = false
            and t.sessionStartedAt is not null and t.expiresAt > :ahora
            order by t.sessionStartedAt desc, t.id desc
            """)
    List<RefreshToken> bloquearSesionesWeb(Long id, LocalDateTime ahora);

    /**
     * Busca un token especifico por su valor (puede estar revocado).
     *
     * @param token token JWT de refresco en texto plano
     * @return token encontrado o vacio
     */
    public Optional<RefreshToken> findByToken(String token);

    /**
     * Busca un token solo si no ha sido revocado.
     *
     * @param token token JWT de refresco en texto plano
     * @return token activo o vacio
     */
    public Optional<RefreshToken> findByTokenAndRevokedFalse(String token);

    /**
     * Elimina tokens expirados (cron o job programado).
     *
     * @param now instante limite a considerar vencido
     */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.expiresAt < :now")
    public void deleteExpiredTokens(LocalDateTime now);

    /**
     * Borra todos los refresh tokens asociados a un usuario.
     *
     * @param usuarioId identificador del usuario
     */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.usuario.id = :usuarioId")
    void deleteByUsuarioId(@Param("usuarioId") Long usuarioId);

    /**
     * Cierra todas las sesiones activas del usuario (cambio de credenciales,
     * detección de reutilización o cierre administrativo). Se borran: solo un
     * refresh ya rotado debe quedar como revocado, porque reutilizarlo delata un robo.
     */
    @Modifying(clearAutomatically = true)
    @Query("DELETE FROM RefreshToken rt WHERE rt.usuario.id = :usuarioId AND rt.revoked = false")
    int eliminarActivasPorUsuarioId(@Param("usuarioId") Long usuarioId);

    /** Cierra la sesión de ese refresh; uno ya rotado se conserva. Repetirlo no tiene efecto. */
    @Modifying
    @Query("DELETE FROM RefreshToken rt WHERE rt.token = :token AND rt.revoked = false")
    void eliminarActivaPorToken(@Param("token") String token);

    /**
     * Lista las sesiones activas y vigentes de un usuario, de la más reciente a la más antigua.
     */
    List<RefreshToken> findByUsuarioIdAndRevokedFalseAndExpiresAtAfterOrderByCreatedAtDesc(
            Long usuarioId, LocalDateTime now);

    /**
     * Busca una sesión por su identificador verificando que pertenece al usuario.
     */
    Optional<RefreshToken> findByIdAndUsuarioId(Long id, Long usuarioId);
}
