package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.EstadoOAuth;
import io.github.jaredmcc4.gtm.domain.RefreshToken;
import io.github.jaredmcc4.gtm.domain.TokenRecuperacion;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.OAuthProvider;
import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import io.github.jaredmcc4.gtm.services.LimpiezaCredenciales;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class RetencionIntegrationTest {
    @Autowired private LimpiezaCredenciales limpieza;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RefreshTokenRepository refresh;
    @Autowired private TokenRecuperacionRepository enlaces;
    @Autowired private EstadoOAuthRepository estados;

    @Test
    void limpiaSoloCredencialesFueraDePlazoYEsIdempotente() {
        var usuario = usuarios.save(Usuario.builder().email("retencion@example.com")
                .nombreUsuario("Retencion").activo(true).contrasenaHash("disabled$test").build());
        var ahora = TiempoUtc.ahora();
        var antiguo = ahora.minusHours(25);
        var reciente = ahora.minusHours(23);
        var futuro = ahora.plusDays(1);
        for (var fecha : new LocalDateTime[]{antiguo, reciente, futuro}) {
            refresh.save(RefreshToken.builder().usuario(usuario).token("test-" + fecha)
                    .revoked(true).expiresAt(fecha).build());
            enlaces.save(TokenRecuperacion.builder().usuario(usuario).tokenHash("test-" + fecha)
                    .expiresAt(fecha).build());
            estados.save(EstadoOAuth.builder().provider(OAuthProvider.GITHUB).stateHash("test-" + fecha)
                    .browserBindingHash("test").codeVerifier("test").redirectUri("https://example.org/")
                    .expiresAt(fecha).build());
        }
        enlaces.save(TokenRecuperacion.builder().usuario(usuario).tokenHash("usado")
                .expiresAt(reciente).usedAt(antiguo).build());
        limpieza.limpiar();
        limpieza.limpiar();
        assertThat(refresh.findByToken("test-" + antiguo)).isEmpty();
        assertThat(enlaces.findByTokenHash("test-" + antiguo)).isEmpty();
        assertThat(enlaces.findByTokenHash("usado")).isEmpty();
        assertThat(estados.findByStateHash("test-" + antiguo)).isEmpty();
        for (var fecha : new LocalDateTime[]{reciente, futuro}) {
            assertThat(refresh.findByToken("test-" + fecha)).isPresent();
            assertThat(enlaces.findByTokenHash("test-" + fecha)).isPresent();
            assertThat(estados.findByStateHash("test-" + fecha)).isPresent();
        }
        assertThat(usuarios.existsById(usuario.getId())).isTrue();
    }
}
