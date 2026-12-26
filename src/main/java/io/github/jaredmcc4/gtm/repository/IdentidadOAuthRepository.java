package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.IdentidadOAuth;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface IdentidadOAuthRepository extends JpaRepository<IdentidadOAuth, Long> {

    Optional<IdentidadOAuth> findByProviderAndProviderSubject(OAuthProvider provider, String providerSubject);

    Optional<IdentidadOAuth> findByUsuarioIdAndProvider(Long usuarioId, OAuthProvider provider);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<IdentidadOAuth> findForUpdateByIdAndUsuarioId(Long id, Long usuarioId);

    List<IdentidadOAuth> findByUsuarioId(Long usuarioId);

    @Modifying
    @Query("DELETE FROM IdentidadOAuth x WHERE x.usuario.id = :usuarioId")
    void deleteByUsuarioId(@Param("usuarioId") Long usuarioId);
}
