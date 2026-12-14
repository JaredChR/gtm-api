package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Recordatorio;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Contrato de recordatorios internos con propiedad por tarea y avisos únicos.
 */
public interface RecordatorioService {

    List<Recordatorio> listarPorUsuario(Long usuarioId);

    List<Recordatorio> listarPorTarea(Long tareaId, Long usuarioId);

    Recordatorio crear(Long tareaId, Long usuarioId, LocalDateTime programadoPara);

    Recordatorio marcarLeido(Long recordatorioId, Long usuarioId);

    void eliminar(Long recordatorioId, Long usuarioId);

    int procesarPendientes();
}
