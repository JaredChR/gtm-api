package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.IdentidadOAuth;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface IdentidadOAuthRepository extends JpaRepository<IdentidadOAuth, Long> {

    Optional<IdentidadOAuth> findByProviderAndProviderSubject(OAuthProvider provider, String providerSubject);

    Optional<IdentidadOAuth> findByUsuarioIdAndProvider(Long usuarioId, OAuthProvider provider);

    void deleteByUsuarioId(Long usuarioId);
}
