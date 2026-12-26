package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;

/**
 * Recordatorios internos en UTC. El procesador marca cada aviso una sola vez
 * y descarta/cancela los recordatorios de tareas cerradas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecordatorioServiceImpl implements RecordatorioService {

    /** Tras una parada larga, el resto se procesa en las siguientes ejecuciones. */
    private static final Limit LOTE = Limit.of(200);
    private static final Limit MAX_ABIERTOS = Limit.of(500);
    /** La web consulta el listado cada minuto: el historial no puede crecer sin fin. */
    private static final Limit MAX_CERRADOS = Limit.of(50);

    private final RecordatorioRepository recordatorioRepository;
    private final TareaRepository tareaRepository;
    private final LimitesUsoService limitesUsoService;

    @Override
    public List<Recordatorio> listarPorUsuario(Long usuarioId) {
        List<Recordatorio> recordatorios = new ArrayList<>(
                recordatorioRepository.findByTareaUsuarioIdAndEstadoInOrderByProgramadoParaAsc(usuarioId,
                        EnumSet.of(Recordatorio.EstadoRecordatorio.PENDIENTE,
                                Recordatorio.EstadoRecordatorio.NOTIFICADO), MAX_ABIERTOS));
        recordatorios.addAll(recordatorioRepository.findByTareaUsuarioIdAndEstadoInOrderByProgramadoParaDesc(
                usuarioId, EnumSet.of(Recordatorio.EstadoRecordatorio.LEIDO,
                        Recordatorio.EstadoRecordatorio.CANCELADO), MAX_CERRADOS));
        recordatorios.sort(Comparator.comparing(Recordatorio::getProgramadoPara));
        return recordatorios;
    }

    @Override
    public List<Recordatorio> listarPorTarea(Long tareaId, Long usuarioId) {
        tareaRepository.findByIdAndUsuarioId(tareaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Tarea no encontrada o no pertenece al usuario."));
        return recordatorioRepository.findByTareaIdOrderByProgramadoParaAsc(tareaId);
    }

    @Override
    @Transactional
    public Recordatorio crear(Long tareaId, Long usuarioId, LocalDateTime programadoPara) {
        limitesUsoService.bloquearCuenta(usuarioId);
        Tarea tarea = tareaRepository.findByIdAndUsuarioId(tareaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Tarea no encontrada o no pertenece al usuario."));
        if (esTareaCerrada(tarea)) {
            throw new IllegalArgumentException("No se pueden crear recordatorios para tareas cerradas.");
        }
        LocalDateTime ahora = TiempoUtc.ahora();
        if (programadoPara == null || !programadoPara.isAfter(ahora)) {
            throw new IllegalArgumentException("La fecha del recordatorio debe ser futura.");
        }
        limitesUsoService.verificarNuevoRecordatorio(tareaId);
        Recordatorio recordatorio = Recordatorio.builder()
                .tarea(tarea)
                .programadoPara(programadoPara)
                .estado(Recordatorio.EstadoRecordatorio.PENDIENTE)
                .build();
        Recordatorio guardado = recordatorioRepository.save(recordatorio);
        log.info("Recordatorio creado para tarea ID: {}", tareaId);
        return guardado;
    }

    @Override
    @Transactional
    public Recordatorio marcarLeido(Long recordatorioId, Long usuarioId) {
        Recordatorio recordatorio = obtenerPropio(recordatorioId, usuarioId);
        if (recordatorio.getEstado() != Recordatorio.EstadoRecordatorio.NOTIFICADO) {
            throw new IllegalArgumentException("Solo se pueden marcar como leídos los recordatorios notificados.");
        }
        recordatorio.setEstado(Recordatorio.EstadoRecordatorio.LEIDO);
        recordatorio.setLeidoEn(TiempoUtc.ahora());
        return recordatorioRepository.save(recordatorio);
    }

    @Override
    @Transactional
    public void eliminar(Long recordatorioId, Long usuarioId) {
        Recordatorio recordatorio = obtenerPropio(recordatorioId, usuarioId);
        recordatorioRepository.delete(recordatorio);
    }

    @Override
    @Transactional
    public int procesarPendientes() {
        LocalDateTime ahora = TiempoUtc.ahora();
        List<Recordatorio> pendientes = recordatorioRepository
                .findByEstadoAndProgramadoParaLessThanEqualOrderByProgramadoParaAsc(
                        Recordatorio.EstadoRecordatorio.PENDIENTE, ahora, LOTE);
        int notificados = 0;
        for (Recordatorio recordatorio : pendientes) {
            if (esTareaCerrada(recordatorio.getTarea())) {
                recordatorio.setEstado(Recordatorio.EstadoRecordatorio.CANCELADO);
            } else {
                recordatorio.setEstado(Recordatorio.EstadoRecordatorio.NOTIFICADO);
                recordatorio.setNotificadoEn(ahora);
                notificados++;
            }
        }
        if (!pendientes.isEmpty()) {
            recordatorioRepository.saveAll(pendientes);
            log.info("Recordatorios procesados: {}, notificados: {}", pendientes.size(), notificados);
        }
        return notificados;
    }

    private Recordatorio obtenerPropio(Long recordatorioId, Long usuarioId) {
        return recordatorioRepository.findByIdAndTareaUsuarioId(recordatorioId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Recordatorio no encontrado."));
    }

    private boolean esTareaCerrada(Tarea tarea) {
        return tarea == null
                || tarea.getEstado() == Tarea.EstadoTarea.COMPLETADA
                || tarea.getEstado() == Tarea.EstadoTarea.CANCELADA;
    }
}
