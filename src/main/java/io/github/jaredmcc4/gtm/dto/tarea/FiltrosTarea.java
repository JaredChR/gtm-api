package io.github.jaredmcc4.gtm.dto.tarea;

import io.github.jaredmcc4.gtm.domain.Tarea;

import java.time.LocalDateTime;

/**
 * Agrupa los filtros opcionales de búsqueda combinada de tareas.
 */
public record FiltrosTarea(
        Tarea.EstadoTarea estado,
        Tarea.Prioridad prioridad,
        String texto,
        Long etiquetaId,
        LocalDateTime desde,
        LocalDateTime hasta
) {
}
