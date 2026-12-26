package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.TokenRecuperacion;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.repository.IdentidadOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.PoliticaPassword;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import io.github.jaredmcc4.gtm.util.TrasConfirmar;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecoveryServiceImpl implements RecoveryService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final int TOKEN_BYTES = 32;

    private final UsuarioRepository usuarioRepository;
    private final TokenRecuperacionRepository tokenRecuperacionRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final IdentidadOAuthRepository identidadOAuthRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final RateLimiterService rateLimiterService;
    private final AsyncTaskExecutor applicationTaskExecutor;

    @Value("${app.password-reset.expiration-minutes:30}")
    private long expirationMinutes;

    @Value("${app.password-reset.base-url:http://localhost:3000}")
    private String baseUrl;

    @Value("${app.mail.from:no-reply@gtm.local}")
    private String fromAddress;

    @Override
    @Transactional
    public void solicitarRecuperacion(String email) {
        if (!StringUtils.hasText(email)) {
            return;
        }
        usuarioRepository.findByEmail(email.trim()).map(Usuario::getId)
                .flatMap(usuarioRepository::bloquearParaSesion).ifPresentOrElse(usuario -> {
            if (!usuario.isActivo()) {
                log.info("Solicitud de recuperación para cuenta no activa");
                return;
            }
            // La respuesta es la misma: revelar el límite confirmaría que la cuenta existe.
            if (!rateLimiterService.permitirRecuperacion(usuario.getId())) {
                log.warn("Límite de correos de recuperación alcanzado para usuario ID: {}", usuario.getId());
                return;
            }
            LocalDateTime ahora = TiempoUtc.ahora();
            tokenRecuperacionRepository.invalidateActiveByUsuarioId(usuario.getId(), ahora);
            String rawToken = generarToken();
            TokenRecuperacion token = TokenRecuperacion.builder()
                    .usuario(usuario)
                    .tokenHash(hashToken(rawToken))
                    .expiresAt(ahora.plusMinutes(expirationMinutes))
                    .build();
            tokenRecuperacionRepository.save(token);
            String destinatario = usuario.getEmail();
            TrasConfirmar.ejecutar(() -> enviarEnSegundoPlano(destinatario, rawToken));
            log.info("Solicitud de recuperación procesada para usuario ID: {}", usuario.getId());
        }, () -> log.info("Solicitud de recuperación para correo no registrado"));
    }

    @Override
    @Transactional
    public String restablecerPassword(String rawToken, String nuevaPassword) {
        if (!StringUtils.hasText(rawToken) || nuevaPassword == null || nuevaPassword.length() < 8 || nuevaPassword.length() > 72) {
            throw new IllegalArgumentException("Datos de recuperación inválidos.");
        }
        PoliticaPassword.exigirLongitudAdmitida(nuevaPassword);
        // Mismo orden de bloqueo que cambiarPassword: primero la cuenta, luego los enlaces.
        String hash = hashToken(rawToken);
        Usuario usuario = tokenRecuperacionRepository.propietario(hash)
                .flatMap(usuarioRepository::bloquearParaSesion).filter(Usuario::isActivo)
                .orElseThrow(() -> new IllegalArgumentException("Token inválido o expirado."));
        LocalDateTime ahora = TiempoUtc.ahora();
        if (tokenRecuperacionRepository.consumir(hash, ahora) != 1) {
            throw new IllegalArgumentException("Token inválido o expirado.");
        }

        usuario.setContrasenaHash(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.saveAndFlush(usuario);
        tokenRecuperacionRepository.invalidateActiveByUsuarioId(usuario.getId(), ahora);
        // Quien recupera la cuenta demuestra que el correo es suyo; un proveedor vinculado
        // antes pudo conectarlo otra persona y seguiría dándole acceso.
        identidadOAuthRepository.deleteByUsuarioId(usuario.getId());
        refreshTokenRepository.eliminarActivasPorUsuarioId(usuario.getId());
        log.info("Contraseña restablecida para usuario ID: {}", usuario.getId());
        return usuario.getEmail();
    }

    /**
     * El SMTP puede tardar segundos: no debe retener la conexión a la base ni
     * delatar, por la demora de la respuesta, qué correos están registrados.
     */
    private void enviarEnSegundoPlano(String destinatario, String rawToken) {
        try {
            applicationTaskExecutor.execute(() -> enviarCorreoRecuperacion(destinatario, rawToken));
        } catch (TaskRejectedException e) {
            log.warn("No se pudo encolar el correo de recuperación");
        }
    }

    private void enviarCorreoRecuperacion(String destinatario, String rawToken) {
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            log.warn("Servicio de correo no configurado; no se envió el correo de recuperación");
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(destinatario);
        message.setSubject("GTM — Recuperación de contraseña");
        message.setText("Solicitaste restablecer tu contraseña. Enlace válido por "
                + expirationMinutes + " minutos:\n\n"
                + baseUrl + "/auth/restablecer?token=" + rawToken
                + "\n\nSi no solicitaste este cambio, ignora este correo.");
        try {
            sender.send(message);
        } catch (MailException e) {
            log.warn("No se pudo enviar el correo de recuperación: {}", e.getClass().getSimpleName());
        }
    }

    private static String generarToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String rawToken) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no disponible", e);
        }
    }
}
