package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.tarea.ActualizarTareaRequest;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Implementacion de {@link TareaService} que aplica validaciones de negocio para tareas.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TareaServiceImpl implements TareaService {

    private final TareaRepository tareaRepository;
    private final EtiquetaRepository etiquetaRepository;

    @Override
    public Page<Tarea> obtenerTareasPorUsuarioId(Long usuarioId, Pageable pageable) {
        log.debug("Obteniendo tareas para el usuario con ID: {}", usuarioId);
        return tareaRepository.findByUsuarioId(usuarioId, pageable);
    }

    @Override
    public Page<Tarea> filtrarTareas(Long usuarioId, Tarea.EstadoTarea estado, String titulo, Tarea.Prioridad prioridad, Pageable pageable) {
        log.debug("""
                Filtrando tareas para el usuario con ID: {}
                Estado: {}
                Titulo: {}
                Prioridad: {}""", usuarioId, estado, titulo, prioridad);
        return tareaRepository.findByFilters(usuarioId, estado, prioridad, titulo, pageable);
    }

    @Override
    public Page<Tarea> buscarTareasPorTexto(Long usuarioId, String texto, Pageable pageable) {
        log.debug("Buscando tareas para el usuario con ID: {} Texto: {}", usuarioId, texto);
        return tareaRepository.searchByTexto(usuarioId, texto, pageable);
    }

    @Override
    public Page<Tarea> obtenerTareasPorEtiquetaId(Long etiquetaId, Long usuarioId, Pageable pageable) {
        log.debug("Obteniendo tareas para el usuario con ID: {} Etiqueta ID: {}", usuarioId, etiquetaId);
        return tareaRepository.findByUsuarioIdAndEtiquetaId(usuarioId, etiquetaId, pageable);
    }

    @Override
    public List<Tarea> obtenerTareasProximasVencimiento(Long usuarioId, int cantidadDias) {
        LocalDateTime ahora = LocalDateTime.now();
        LocalDateTime limite = ahora.plusDays(cantidadDias);
        log.debug("Obteniendo tareas proximas a vencer Usuario ID: {} Desde: {} Hasta: {}", usuarioId, ahora, limite);
        return tareaRepository.findProximasVencer(usuarioId, ahora, limite);
    }

    @Override
    public Tarea obtenerTareaPorIdYUsuarioId(Long tareaId, Long usuarioId) {
        log.debug("Obteniendo tarea con ID: {} Usuario ID: {}", tareaId, usuarioId);
        return tareaRepository.findByIdAndUsuarioId(tareaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("No encontrada o no pertenece al usuario"));
    }

    @Override
    @Transactional
    public Tarea crearTarea(Tarea tarea, Usuario usuario, Set<Long> etiquetasIds) {
        log.info("Creando nueva tarea para el usuario con ID: {}", usuario.getId());
        tarea.setUsuario(usuario);
        validarTarea(tarea);
        if (etiquetasIds != null) {
            tarea.setEtiquetas(resolverEtiquetasDelUsuario(etiquetasIds, usuario.getId()));
        }
        return tareaRepository.save(tarea);
    }

    @Override
    @Transactional
    public Tarea actualizarTarea(Long tareaId, ActualizarTareaRequest request, Long usuarioId) {
        log.info("Actualizando tarea con ID: {} Usuario ID: {}", tareaId, usuarioId);
        Tarea tareaExistente = obtenerTareaPorIdYUsuarioId(tareaId, usuarioId);

        if (request.isTituloPresente()) {
            if (request.getTitulo() == null || request.getTitulo().trim().isEmpty()) {
                throw new IllegalArgumentException("El título de la tarea no puede estar vacío");
            }
            tareaExistente.setTitulo(request.getTitulo());
        }
        if (request.isDescripcionPresente()) {
            tareaExistente.setDescripcion(request.getDescripcion());
        }
        if (request.isPrioridadPresente()) {
            if (request.getPrioridad() == null) {
                throw new IllegalArgumentException("La prioridad de la tarea no puede ser nula");
            }
            tareaExistente.setPrioridad(request.getPrioridad());
        }
        if (request.isEstadoPresente()) {
            if (request.getEstado() == null) {
                throw new IllegalArgumentException("El estado de la tarea no puede ser nulo");
            }
            tareaExistente.setEstado(request.getEstado());
        }
        if (request.isFechaVencimientoPresente()) {
            tareaExistente.setFechaVencimiento(request.getFechaVencimiento());
        }
        if (request.isEtiquetasIdsPresente()) {
            if (request.getEtiquetasIds() == null) {
                throw new IllegalArgumentException("etiquetasIds no puede ser nulo; usa [] para limpiar");
            }
            tareaExistente.setEtiquetas(resolverEtiquetasDelUsuario(request.getEtiquetasIds(), usuarioId));
        }

        validarTarea(tareaExistente);
        return tareaRepository.save(tareaExistente);
    }

    @Override
    @Transactional
    public void eliminarTarea(Long tareaId, Long usuarioId) {
        log.info("Eliminando tarea con ID: {} Usuario ID: {}", tareaId, usuarioId);
        Tarea tareaExistente = obtenerTareaPorIdYUsuarioId(tareaId, usuarioId);
        tareaRepository.delete(tareaExistente);
    }

    @Override
    public long contarTareasPorEstado(Long usuarioId, Tarea.EstadoTarea estado) {
        return tareaRepository.countByUsuarioIdAndEstado(usuarioId, estado);
    }

    private Set<Etiqueta> resolverEtiquetasDelUsuario(Set<Long> etiquetasIds, Long usuarioId) {
        if (etiquetasIds.isEmpty()) {
            return new HashSet<>();
        }
        if (etiquetasIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("La lista de etiquetas contiene un identificador nulo");
        }
        List<Etiqueta> encontradas = etiquetaRepository.findAllById(etiquetasIds);
        boolean todasDelUsuario = encontradas.size() == etiquetasIds.size()
                && encontradas.stream().allMatch(etiqueta ->
                        etiqueta.getUsuario() != null
                                && etiqueta.getUsuario().getId() != null
                                && etiqueta.getUsuario().getId().equals(usuarioId));
        if (!todasDelUsuario) {
            throw new ResourceNotFoundException("Una o más etiquetas no existen o no pertenecen al usuario");
        }
        return new HashSet<>(encontradas);
    }

    /**
     * Valida titulo y longitud minima/maxima de la tarea.
     */
    private void validarTarea(Tarea tarea) {
        if (tarea.getTitulo() == null || tarea.getTitulo().trim().isEmpty()) {
            throw new IllegalArgumentException("El título de la tarea no puede estar vacío");
        }
        if (tarea.getTitulo().length() < 3 || tarea.getTitulo().length() > 120) {
            throw new IllegalArgumentException("El titulo debe tener Entre 3 y 120 caracteres");
        }
    }
}
