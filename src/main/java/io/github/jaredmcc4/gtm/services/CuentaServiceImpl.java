package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.CredencialesInvalidasException;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.EstadoOAuthRepository;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.IdentidadOAuthRepository;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CuentaServiceImpl implements CuentaService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TareaRepository tareaRepository;
    private final AdjuntoRepository adjuntoRepository;
    private final RecordatorioRepository recordatorioRepository;
    private final EtiquetaRepository etiquetaRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenRecuperacionRepository tokenRecuperacionRepository;
    private final IdentidadOAuthRepository identidadOAuthRepository;
    private final EstadoOAuthRepository estadoOAuthRepository;
    private final ArchivosAdjuntos archivosAdjuntos;

    @Override
    @Transactional
    public void eliminarCuenta(Long usuarioId, String passwordActual) {
        // Bloqueada antes de leer las rutas: una subida en curso dejaría su archivo huérfano.
        Usuario usuario = usuarioRepository.bloquearParaSesion(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
        if (passwordActual == null || !passwordEncoder.matches(passwordActual, usuario.getContrasenaHash())) {
            throw new CredencialesInvalidasException(CodigoError.ACCOUNT_DELETE_WRONG_PASSWORD, "Contraseña incorrecta.");
        }

        archivosAdjuntos.borrarTrasConfirmar(adjuntoRepository.findPathsByUsuarioId(usuarioId));
        recordatorioRepository.deleteByUsuarioId(usuarioId);
        tareaRepository.deleteByUsuarioId(usuarioId);
        etiquetaRepository.deleteByUsuarioId(usuarioId);
        refreshTokenRepository.deleteByUsuarioId(usuarioId);
        tokenRecuperacionRepository.deleteByUsuarioId(usuarioId);
        identidadOAuthRepository.deleteByUsuarioId(usuarioId);
        estadoOAuthRepository.deleteByLinkUsuarioId(usuarioId);
        usuarioRepository.delete(usuario);
        usuarioRepository.flush();
        log.info("Cuenta eliminada para usuario ID: {}", usuarioId);
    }
}
