package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.ReglaNegocioException;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.RefreshTokenRepository;
import io.github.jaredmcc4.gtm.repository.TokenRecuperacionRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.PoliticaPassword;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Implementacion de {@link UsuarioService} orientada a perfil y cambio de contraseña.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UsuarioServiceImpl implements UsuarioService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenRecuperacionRepository tokenRecuperacionRepository;

    /**
     * Recupera un usuario por ID o lanza excepcion si no existe.
     */
    @Override
    public Usuario obtenerUsuarioPorId(Long usuarioId) {
        log.debug("Obteniendo usuario con ID: {}", usuarioId);
        return usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    private Usuario bloquearParaEdicion(Long usuarioId) {
        return usuarioRepository.bloquearParaSesion(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    /**
     * Actualiza nombre y zona horaria cuando se proporcionan valores validos.
     */
    @Override
    @Transactional
    public Usuario actualizarUsuario(Long usuarioId, Usuario datosActualizados) {
        log.info("Actualizando usuario con ID: {}", usuarioId);
        Usuario usuario = bloquearParaEdicion(usuarioId);
        if (datosActualizados.getNombreUsuario() != null && !datosActualizados.getNombreUsuario().isBlank()) {
            if (datosActualizados.getNombreUsuario().length() > 120) {
                throw new IllegalArgumentException("El nombre de usuario no puede ser mayor a 120 caracteres.");
            }
            usuario.setNombreUsuario(datosActualizados.getNombreUsuario());
        }

        if (datosActualizados.getZonaHoraria() != null) {
            String zonaHoraria = datosActualizados.getZonaHoraria().trim();
            if (!zonaHoraria.isEmpty()) {
                if (zonaHoraria.length() > 64) {
                    throw new IllegalArgumentException("La zona horaria no puede ser mayor a 64 caracteres.");
                }
                try {
                    ZoneId.of(zonaHoraria);
                } catch (DateTimeException e) {
                    throw new IllegalArgumentException("Zona horaria inválida.");
                }
                usuario.setZonaHoraria(zonaHoraria);
            }
        }

        return usuarioRepository.save(usuario);
    }

    /**
     * Cambia la contraseña validando la actual y reglas basicas de longitud y diferencia.
     */
    @Override
    @Transactional
    public void cambiarPassword(Long usuarioId, String passwordActual, String passwordNueva) {
        log.info("Cambiando contraseña del usuario con ID: {}", usuarioId);
        Usuario usuario = bloquearParaEdicion(usuarioId);
        if (!passwordEncoder.matches(passwordActual, usuario.getContrasenaHash())) {
            throw new ReglaNegocioException(CodigoError.PASSWORD_CURRENT_INCORRECT, "La contraseña actual es incorrecta.");
        }
        if (passwordNueva == null || passwordNueva.length() < 8) {
            throw new ReglaNegocioException(CodigoError.PASSWORD_TOO_SHORT, "La contraseña nueva debe tener al menos 8 caracteres.");
        }
        PoliticaPassword.exigirLongitudAdmitida(passwordNueva);
        if (passwordEncoder.matches(passwordNueva, usuario.getContrasenaHash())) {
            throw new ReglaNegocioException(CodigoError.PASSWORD_SAME_AS_CURRENT, "La contraseña nueva debe ser diferente de la actual.");
        }

        usuario.setContrasenaHash(passwordEncoder.encode(passwordNueva));
        // Se fuerza el flush antes de las actualizaciones masivas que limpian el contexto JPA.
        usuarioRepository.saveAndFlush(usuario);
        // Cambiar la contraseña invalida todas las sesiones y enlaces de recuperación vigentes.
        refreshTokenRepository.eliminarActivasPorUsuarioId(usuarioId);
        tokenRecuperacionRepository.invalidateActiveByUsuarioId(usuarioId, TiempoUtc.ahora());
    }
}

