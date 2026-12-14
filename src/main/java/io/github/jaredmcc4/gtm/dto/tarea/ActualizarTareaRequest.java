package io.github.jaredmcc4.gtm.dto.tarea;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Set;

/**
 * Payload de actualización parcial de una tarea.
 * Distingue campos ausentes (se conservan) de valores explícitos (incluido null
 * para descripción y fecha de vencimiento, o conjunto vacío para etiquetas).
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ActualizarTareaRequest {
    @Size(min = 3, max = 120)
    @Schema(example = "Actualizar dashboard de métricas")
    private String titulo;

    @Schema(example = "Agregar gráfico de latencia por endpoint", nullable = true)
    private String descripcion;

    @Schema(description = "Prioridad de la tarea")
    private Tarea.Prioridad prioridad;

    @Schema(description = "Estado de la tarea")
    private Tarea.EstadoTarea estado;

    @Schema(description = "Fecha de vencimiento en ISO; null explícito la elimina", example = "2025-12-31T12:00:00", nullable = true)
    private LocalDateTime fechaVencimiento;

    @Schema(description = "IDs de etiquetas asociadas; [] elimina todas")
    private Set<Long> etiquetasIds;

    @JsonIgnore
    @Builder.Default
    private boolean tituloPresente = false;
    @JsonIgnore
    @Builder.Default
    private boolean descripcionPresente = false;
    @JsonIgnore
    @Builder.Default
    private boolean prioridadPresente = false;
    @JsonIgnore
    @Builder.Default
    private boolean estadoPresente = false;
    @JsonIgnore
    @Builder.Default
    private boolean fechaVencimientoPresente = false;
    @JsonIgnore
    @Builder.Default
    private boolean etiquetasIdsPresente = false;

    @JsonSetter("titulo")
    public void setTitulo(String titulo) {
        this.titulo = titulo;
        this.tituloPresente = true;
    }

    @JsonSetter("descripcion")
    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
        this.descripcionPresente = true;
    }

    @JsonSetter("prioridad")
    public void setPrioridad(Tarea.Prioridad prioridad) {
        this.prioridad = prioridad;
        this.prioridadPresente = true;
    }

    @JsonSetter("estado")
    public void setEstado(Tarea.EstadoTarea estado) {
        this.estado = estado;
        this.estadoPresente = true;
    }

    @JsonSetter("fechaVencimiento")
    public void setFechaVencimiento(LocalDateTime fechaVencimiento) {
        this.fechaVencimiento = fechaVencimiento;
        this.fechaVencimientoPresente = true;
    }

    @JsonSetter("etiquetasIds")
    public void setEtiquetasIds(Set<Long> etiquetasIds) {
        this.etiquetasIds = etiquetasIds;
        this.etiquetasIdsPresente = true;
    }
}
