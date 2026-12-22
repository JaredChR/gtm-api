package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.SesionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class RotacionIntegrationTest {
    @Autowired private SesionService sesiones;
    @Autowired private UsuarioRepository usuarios;
    @Autowired private RefreshTokenRepository tokens;
    @Autowired private TransactionTemplate tx;

    @Test
    void dosRenovacionesSoloEmitenUnaSesionYLaRevocacionPersisteTrasEl401() throws Exception {
        Usuario usuario = usuarios.save(Usuario.builder().email("rotacion@example.com")
                .nombreUsuario("Rotacion").activo(true).roles(Set.of()).contrasenaHash("disabled$test").build());
        try (var pool = Executors.newFixedThreadPool(2)) {
            var inicial = sesiones.iniciarSesionParaUsuario(usuario);
            Callable<Boolean> renovar = () -> {
                try {
                    sesiones.renovarSesion(inicial.refreshToken());
                    return true;
                } catch (UnauthorizedException e) {
                    return false;
                }
            };
            var a = pool.submit(renovar);
            var b = pool.submit(renovar);
            assertThat(java.util.List.of(a.get(), b.get())).containsExactlyInAnyOrder(true, false);
            assertThat(sesiones.listarSesionesActivas(usuario.getId(), null)).isEmpty();
        } finally {
            tx.executeWithoutResult(status -> {
                tokens.deleteByUsuarioId(usuario.getId());
                usuarios.deleteById(usuario.getId());
            });
        }
    }
}
