package io.github.jaredmcc4.gtm.repository;

import io.github.jaredmcc4.gtm.domain.Recordatorio;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Persistencia de recordatorios internos validando propiedad a través de la tarea.
 */
public interface RecordatorioRepository extends JpaRepository<Recordatorio, Long> {

    List<Recordatorio> findByTareaUsuarioIdOrderByProgramadoParaAsc(Long usuarioId);

    List<Recordatorio> findByTareaIdOrderByProgramadoParaAsc(Long tareaId);

    Optional<Recordatorio> findByIdAndTareaUsuarioId(Long id, Long usuarioId);

    /** Carga también la tarea: el procesador consulta su estado en cada recordatorio. */
    @EntityGraph(attributePaths = "tarea")
    List<Recordatorio> findByEstadoAndProgramadoParaLessThanEqualOrderByProgramadoParaAsc(
            Recordatorio.EstadoRecordatorio estado, LocalDateTime limite, Limit maximo);

    long countByTareaId(Long tareaId);

    void deleteByTareaId(Long tareaId);
}
