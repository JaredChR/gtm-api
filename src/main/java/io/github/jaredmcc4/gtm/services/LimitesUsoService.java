package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.ReglaNegocioException;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.repository.UsuarioRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

/**
 * Topes de cantidad por cuenta. Solo impiden crear: lo que ya existe por encima
 * de un tope se conserva y se puede editar o eliminar.
 *
 * <p>Las creaciones de una misma cuenta se serializan bloqueando su fila, de modo
 * que dos peticiones simultáneas no superen el tope. El bloqueo debe ser la
 * primera lectura de la transacción: así el recuento ve lo ya confirmado.
 */
@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.MANDATORY)
public class LimitesUsoService {

    private final UsuarioRepository usuarioRepository;
    private final TareaRepository tareaRepository;
    private final EtiquetaRepository etiquetaRepository;
    private final AdjuntoRepository adjuntoRepository;

    @Value("${app.limits.tasks-per-day:30}")
    private int tareasPorDia;

    @Value("${app.limits.labels-per-user:30}")
    private int etiquetasPorUsuario;

    @Value("${app.limits.attachments-per-task:10}")
    private int adjuntosPorTarea;

    /** Bloquea la cuenta hasta el final de la transacción en curso. */
    public Usuario bloquearCuenta(Long usuarioId) {
        return usuarioRepository.bloquearParaSesion(usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado."));
    }

    /** El día empieza a medianoche en la zona horaria guardada en el perfil. */
    public void verificarNuevaTarea(Long usuarioId) {
        Usuario usuario = bloquearCuenta(usuarioId);
        LocalDateTime inicio = inicioDelDiaUtc(zonaDe(usuario));
        if (tareaRepository.countByUsuarioIdAndCreatedAtGreaterThanEqual(usuarioId, inicio) >= tareasPorDia) {
            throw new ReglaNegocioException(CodigoError.TASK_DAILY_LIMIT_REACHED,
                    "Alcanzaste el máximo de " + tareasPorDia + " tareas nuevas por día.");
        }
    }

    public void verificarNuevaEtiqueta(Long usuarioId) {
        bloquearCuenta(usuarioId);
        if (etiquetaRepository.countByUsuarioId(usuarioId) >= etiquetasPorUsuario) {
            throw new ReglaNegocioException(CodigoError.LABEL_LIMIT_REACHED,
                    "Alcanzaste el máximo de " + etiquetasPorUsuario + " etiquetas.");
        }
    }

    /** Requiere haber bloqueado la cuenta y comprobado que la tarea es suya. */
    public void verificarNuevoAdjunto(Long tareaId) {
        if (adjuntoRepository.countByTareaId(tareaId) >= adjuntosPorTarea) {
            throw new ReglaNegocioException(CodigoError.ATTACHMENT_LIMIT_REACHED,
                    "La tarea alcanzó el máximo de " + adjuntosPorTarea + " archivos.");
        }
    }

    private static LocalDateTime inicioDelDiaUtc(ZoneId zona) {
        return TiempoUtc.desdeInstant(LocalDate.now(zona).atStartOfDay(zona).toInstant());
    }

    private static ZoneId zonaDe(Usuario usuario) {
        try {
            return usuario.getZonaHoraria() == null ? ZoneOffset.UTC : ZoneId.of(usuario.getZonaHoraria());
        } catch (DateTimeException e) {
            return ZoneOffset.UTC;
        }
    }
}
