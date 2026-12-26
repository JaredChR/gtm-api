package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.dto.tarea.ActualizarTareaRequest;
import io.github.jaredmcc4.gtm.dto.tarea.FiltrosTarea;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import io.github.jaredmcc4.gtm.repository.RecordatorioRepository;
import io.github.jaredmcc4.gtm.repository.TareaRepository;
import io.github.jaredmcc4.gtm.util.TiempoUtc;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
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

    /** La interfaz admite 2000; el margen conserva textos antiguos sin llegar al tope de TEXT. */
    private static final int MAX_DESCRIPCION = 10_000;

    /** Tope de las vistas sin paginar: muy por encima de un uso real y acotado en memoria. */
    private static final Limit MAX_SIN_PAGINAR = Limit.of(1_000);

    private static final FiltrosTarea SIN_FILTROS = new FiltrosTarea(null, null, null, null, null, null);

    private final TareaRepository tareaRepository;
    private final EtiquetaRepository etiquetaRepository;
    private final RecordatorioRepository recordatorioRepository;
    private final LimitesUsoService limitesUsoService;
    private final AdjuntoRepository adjuntoRepository;
    private final ArchivosAdjuntos archivosAdjuntos;

    @Override
    public Page<Tarea> obtenerTareasPorUsuarioId(Long usuarioId, Pageable pageable) {
        log.debug("Obteniendo tareas para el usuario con ID: {}", usuarioId);
        return conEtiquetas(tareaRepository.buscarConFiltros(usuarioId, SIN_FILTROS, pageable));
    }

    @Override
    public Page<Tarea> filtrarTareas(Long usuarioId, Tarea.EstadoTarea estado, String titulo, Tarea.Prioridad prioridad, Pageable pageable) {
        log.debug("Filtrando tareas para el usuario con ID: {} Estado: {} Prioridad: {}",
                usuarioId, estado, prioridad);
        return conEtiquetas(tareaRepository.findByFilters(usuarioId, estado, prioridad, titulo, pageable));
    }

    @Override
    public Page<Tarea> buscarTareasPorTexto(Long usuarioId, String texto, Pageable pageable) {
        log.debug("Buscando tareas para el usuario con ID: {}", usuarioId);
        return conEtiquetas(tareaRepository.searchByTexto(usuarioId, texto, pageable));
    }

    @Override
    public Page<Tarea> obtenerTareasPorEtiquetaId(Long etiquetaId, Long usuarioId, Pageable pageable) {
        log.debug("Obteniendo tareas para el usuario con ID: {} Etiqueta ID: {}", usuarioId, etiquetaId);
        return conEtiquetas(tareaRepository.findByUsuarioIdAndEtiquetaId(usuarioId, etiquetaId, pageable));
    }

    @Override
    public List<Tarea> obtenerTareasProximasVencimiento(Long usuarioId, int cantidadDias) {
        if (cantidadDias < 1 || cantidadDias > 90) {
            throw new IllegalArgumentException("La cantidad de días debe estar entre 1 y 90.");
        }
        LocalDateTime ahora = TiempoUtc.ahora();
        LocalDateTime limite = ahora.plusDays(cantidadDias);
        log.debug("Obteniendo tareas proximas a vencer Usuario ID: {} Desde: {} Hasta: {}", usuarioId, ahora, limite);
        return conEtiquetas(tareaRepository.findProximasVencer(usuarioId, ahora, limite, MAX_SIN_PAGINAR));
    }

    @Override
    public Tarea obtenerTareaPorIdYUsuarioId(Long tareaId, Long usuarioId) {
        log.debug("Obteniendo tarea con ID: {} Usuario ID: {}", tareaId, usuarioId);
        Tarea tarea = tareaRepository.findByIdAndUsuarioId(tareaId, usuarioId)
                .orElseThrow(() -> new ResourceNotFoundException("No encontrada o no pertenece al usuario"));
        Hibernate.initialize(tarea.getEtiquetas());
        return tarea;
    }

    /**
     * Las etiquetas forman parte de toda respuesta: se cargan por lotes dentro
     * de la transacción, porque la sesión JPA no sigue abierta al serializar.
     */
    private static <T extends Iterable<Tarea>> T conEtiquetas(T tareas) {
        tareas.forEach(tarea -> Hibernate.initialize(tarea.getEtiquetas()));
        return tareas;
    }

    @Override
    @Transactional
    public Tarea crearTarea(Tarea tarea, Usuario usuario, Set<Long> etiquetasIds) {
        log.info("Creando nueva tarea para el usuario con ID: {}", usuario.getId());
        tarea.setUsuario(usuario);
        validarTarea(tarea);
        limitesUsoService.verificarNuevaTarea(usuario.getId());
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
        verificarVersionVigente(tareaExistente, request.getVersion());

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
        // El flush incrementa @Version antes de responder: el cliente recibe la
        // versión vigente y puede reenviarla en su siguiente edición.
        return tareaRepository.saveAndFlush(tareaExistente);
    }

    /**
     * {@code @Version} solo detecta transacciones simultáneas; la versión enviada
     * por el cliente detecta ediciones basadas en una lectura ya desactualizada.
     */
    private static void verificarVersionVigente(Tarea tarea, Long versionLeida) {
        if (versionLeida != null && !versionLeida.equals(tarea.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(Tarea.class, tarea.getId());
        }
    }

    @Override
    @Transactional
    public void eliminarTarea(Long tareaId, Long usuarioId) {
        log.info("Eliminando tarea con ID: {} Usuario ID: {}", tareaId, usuarioId);
        // Antes de leer las rutas: una subida en curso dejaría su archivo huérfano.
        limitesUsoService.bloquearCuenta(usuarioId);
        Tarea tareaExistente = obtenerTareaPorIdYUsuarioId(tareaId, usuarioId);
        // La base elimina las filas en cascada; los archivos hay que borrarlos aparte.
        archivosAdjuntos.borrarTrasConfirmar(adjuntoRepository.findPathsByTareaId(tareaId));
        recordatorioRepository.deleteByTareaId(tareaId);
        tareaRepository.delete(tareaExistente);
    }

    @Override
    public long contarTareasPorEstado(Long usuarioId, Tarea.EstadoTarea estado) {
        return tareaRepository.countByUsuarioIdAndEstado(usuarioId, estado);
    }

    @Override
    public long contarTareasPorUsuarioId(Long usuarioId) {
        return tareaRepository.countByUsuarioId(usuarioId);
    }

    @Override
    public Page<Tarea> buscarTareasConFiltros(Long usuarioId, FiltrosTarea filtros, Pageable pageable) {
        String textoNormalizado = filtros.texto() == null || filtros.texto().isBlank()
                ? null
                : filtros.texto().trim();
        validarRangoOpcional(filtros.desde(), filtros.hasta());
        FiltrosTarea normalizados = new FiltrosTarea(
                filtros.estado(), filtros.prioridad(), textoNormalizado,
                filtros.etiquetaId(), filtros.desde(), filtros.hasta());
        log.debug("Buscando tareas combinadas Usuario ID: {} Estado: {} Prioridad: {}",
                usuarioId, filtros.estado(), filtros.prioridad());
        return conEtiquetas(tareaRepository.buscarConFiltros(usuarioId, normalizados, pageable));
    }

    @Override
    public List<Tarea> obtenerTareasEnRango(Long usuarioId, LocalDateTime desde, LocalDateTime hasta) {
        if (desde == null || hasta == null) {
            throw new IllegalArgumentException("Las fechas desde y hasta son obligatorias.");
        }
        validarRango(desde, hasta);
        log.debug("Obteniendo tareas en rango Usuario ID: {} Desde: {} Hasta: {}", usuarioId, desde, hasta);
        return conEtiquetas(tareaRepository.findEnRangoCalendario(usuarioId, desde, hasta, MAX_SIN_PAGINAR));
    }

    private void validarRangoOpcional(LocalDateTime desde, LocalDateTime hasta) {
        if (desde != null && hasta != null) {
            validarRango(desde, hasta);
        }
    }

    private void validarRango(LocalDateTime desde, LocalDateTime hasta) {
        if (desde.isAfter(hasta)) {
            throw new IllegalArgumentException("La fecha desde no puede ser posterior a la fecha hasta.");
        }
        if (desde.plusDays(366).isBefore(hasta)) {
            throw new IllegalArgumentException("El rango de fechas no puede exceder 366 días.");
        }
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
            throw new ResourceNotFoundException(CodigoError.LABEL_NOT_FOUND, "Una o más etiquetas no existen o no pertenecen al usuario");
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
        if (tarea.getDescripcion() != null && tarea.getDescripcion().length() > MAX_DESCRIPCION) {
            throw new IllegalArgumentException("La descripción no puede exceder los " + MAX_DESCRIPCION + " caracteres");
        }
    }
}
