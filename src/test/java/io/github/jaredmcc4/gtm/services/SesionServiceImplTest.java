package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("SesionServiceImpl - correo del inicio de sesión")
class SesionServiceImplTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RateLimiterService rateLimiterService;
    @InjectMocks private SesionServiceImpl service;

    @Test
    @DisplayName("una variante con acentos, que MySQL da por igual, no permite probar contraseñas")
    void varianteAcentuadaNoLlegaALaCuenta() {
        Usuario usuario = Usuario.builder().email("jared@example.com").contrasenaHash("hash-real").activo(true).build();
        when(usuarioRepository.findByEmailWithRoles("jàred@example.com")).thenReturn(Optional.of(usuario));
        LoginRequest request = LoginRequest.builder().email("jàred@example.com").password("Password1!").build();

        assertThatThrownBy(() -> service.iniciarSesion(request, false)).isInstanceOf(BadCredentialsException.class);
        verify(passwordEncoder, never()).matches(any(), eq("hash-real"));
    }
}
