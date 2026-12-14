package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.dto.tarea.FiltrosTarea;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Consulta combinada de tareas con filtros opcionales.
 */
public interface TareaRepositoryCustom {

    Page<Tarea> buscarConFiltros(Long usuarioId, FiltrosTarea filtros, Pageable pageable);
}
