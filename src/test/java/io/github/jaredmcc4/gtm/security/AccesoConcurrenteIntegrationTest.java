package io.github.jaredmcc4.gtm.security;

import io.github.jaredmcc4.gtm.domain.Rol;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.auth.LoginRequest;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.RolRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.services.SesionService;
import io.github.jaredmcc4.gtm.services.UsuarioService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(classes = io.github.jaredmcc4.gtm.GtmApiApplication.class)
@DisplayName("Inicio de sesión mientras cambia la contraseña")
class AccesoConcurrenteIntegrationTest {

    private static final BCryptPasswordEncoder BCRYPT = new BCryptPasswordEncoder(4);

    @Autowired private SesionService sesionService;
    @Autowired private UsuarioService usuarioService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private RolRepository rolRepository;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private TransactionTemplate transacciones;
    @MockitoBean private PasswordEncoder passwordEncoder;

    private Usuario ana;

    @BeforeEach
    void setUp() {
        limpiar();
        when(passwordEncoder.encode(any())).thenAnswer(i -> BCRYPT.encode(i.getArgument(0)));
        when(passwordEncoder.matches(any(), any()))
                .thenAnswer(i -> BCRYPT.matches(i.getArgument(0), i.getArgument(1)));
        ana = transacciones.execute(estado -> {
            Rol rol = rolRepository.save(Rol.builder().nombreRol("USER").build());
            return usuarioRepository.save(Usuario.builder().email("ana@example.com")
                    .contrasenaHash(BCRYPT.encode("Password1!")).nombreUsuario("Ana").activo(true)
                    .roles(Set.of(rol)).build());
        });
    }

    @AfterEach
    void limpiar() {
        refreshTokenRepository.deleteAll();
        usuarioRepository.deleteAll();
        rolRepository.deleteAll();
    }

    @Test
    @DisplayName("una contraseña que deja de valer durante la comprobación no abre sesión")
    void contrasenaCambiadaDuranteElAcceso() {
        AtomicReference<Boolean> conTransaccion = new AtomicReference<>();
        when(passwordEncoder.matches(any(), any())).thenAnswer(i -> {
            boolean valida = BCRYPT.matches(i.getArgument(0), i.getArgument(1));
            if (conTransaccion.compareAndSet(null, TransactionSynchronizationManager.isActualTransactionActive())) {
                usuarioService.cambiarPassword(ana.getId(), "Password1!", "NuevaClave2!");
            }
            return valida;
        });

        assertThatThrownBy(() -> sesionService.iniciarSesion(new LoginRequest("ana@example.com", "Password1!"), false))
                .isInstanceOf(BadCredentialsException.class);

        assertThat(refreshTokenRepository.count()).isZero();
        assertThat(conTransaccion.get()).as("BCrypt no debe retener una conexión").isFalse();
        assertThat(sesionService.iniciarSesion(new LoginRequest("ana@example.com", "NuevaClave2!"), false)).isNotNull();
    }
}