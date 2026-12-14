package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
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

    private final RecordatorioRepository recordatorioRepository;
    private final TareaRepository tareaRepository;

    @Override
    public List<Recordatorio> listarPorUsuario(Long usuarioId) {
        return recordatorioRepository.findByTareaUsuarioIdOrderByProgramadoParaAsc(usuarioId);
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
        Tarea tarea = tareaRepository.findByIdAndUsuarioId(tareaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("Tarea no encontrada o no pertenece al usuario."));
        if (esTareaCerrada(tarea)) {
            throw new IllegalArgumentException("No se pueden crear recordatorios para tareas cerradas.");
        }
        LocalDateTime ahora = LocalDateTime.now(ZoneOffset.UTC);
        if (programadoPara == null || !programadoPara.isAfter(ahora)) {
            throw new IllegalArgumentException("La fecha del recordatorio debe ser futura.");
        }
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
        recordatorio.setLeidoEn(LocalDateTime.now(ZoneOffset.UTC));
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
        LocalDateTime ahora = LocalDateTime.now(ZoneOffset.UTC);
        List<Recordatorio> pendientes = recordatorioRepository
                .findByEstadoAndProgramadoParaLessThanEqual(
                        Recordatorio.EstadoRecordatorio.PENDIENTE, ahora);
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
