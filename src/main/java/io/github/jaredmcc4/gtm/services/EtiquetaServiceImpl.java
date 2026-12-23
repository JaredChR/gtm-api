package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Etiqueta;
import io.github.jaredmcc4.gtm.domain.Usuario;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.DuplicateResourceException;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.EtiquetaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Implementacion de {@link EtiquetaService} que gestiona etiquetas con reglas de unicidad
 * por usuario y validacion de color hexadecimal.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EtiquetaServiceImpl implements EtiquetaService {

    private final EtiquetaRepository etiquetaRepository;
    private final LimitesUsoService limitesUsoService;
    private static final Pattern COLOR_HEX_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");

    /**
     * Lista todas las etiquetas de un usuario.
     */
    @Override
    public List<Etiqueta> obtenerEtiquetasPorUsuarioId(Long usuarioId) {
        log.debug("Obteniendo etiquetas para el usuario con ID: {}", usuarioId);
        return etiquetaRepository.findByUsuarioId(usuarioId);
    }

    /**
     * Crea una etiqueta unica para el usuario tras validar nombre y color.
     */
    @Override
    @Transactional
    public Etiqueta crearEtiqueta(Etiqueta etiqueta, Usuario usuario) {
        if (etiqueta == null || usuario == null) {
            throw new IllegalArgumentException("La etiqueta y el usuario son obligatorios.");
        }
        log.info("Creando nueva etiqueta para el usuario con ID: {}", usuario.getId());
        limitesUsoService.verificarNuevaEtiqueta(usuario.getId());

        if (existeEtiquetaPorNombreYUsuarioId(etiqueta.getNombre(), usuario.getId())) {
            throw new DuplicateResourceException(CodigoError.LABEL_DUPLICATE, "Ya existe una etiqueta con el nombre: " + etiqueta.getNombre());
        }

        // Un cliente nunca puede imponer el ID de una etiqueta ajena existente.
        etiqueta.setId(null);
        etiqueta.setUsuario(usuario);
        validarEtiqueta(etiqueta);
        return etiquetaRepository.save(etiqueta);
    }

    /**
     * Obtiene una etiqueta y verifica que pertenezca al usuario.
     */
    @Override
    public Etiqueta obtenerEtiquetaPorIdYUsuarioId(Long etiquetaId, Long usuarioId) {
        log.debug("Obteniendo etiqueta con ID: {} Usuario ID: {}", etiquetaId, usuarioId);
        Etiqueta etiqueta = etiquetaRepository.findById(etiquetaId)
                .orElseThrow(() -> new IllegalArgumentException("Etiqueta no encontrada con ID: " + etiquetaId));

        if (!etiqueta.getUsuario().getId().equals(usuarioId)) {
            throw new UnauthorizedException(CodigoError.RESOURCE_ACCESS_DENIED, "No cuenta con permisos para acceder a esta etiqueta.");
        }

        return etiqueta;
    }

    /**
     * Actualiza nombre y color, asegurando unicidad por usuario.
     */
    @Override
    @Transactional
    public Etiqueta actualizarEtiqueta(Long etiquetaId, Etiqueta etiquetaActualizada, Long usuarioId) {
        if (etiquetaActualizada == null) {
            throw new IllegalArgumentException("La etiqueta a actualizar es obligatoria.");
        }
        log.info("Actualizando etiqueta con ID: {} Usuario ID: {}", etiquetaId, usuarioId);
        Etiqueta etiquetaActual = obtenerEtiquetaPorIdYUsuarioId(etiquetaId, usuarioId);

        if (!etiquetaActual.getNombre().equals(etiquetaActualizada.getNombre()) &&
                existeEtiquetaPorNombreYUsuarioId(etiquetaActualizada.getNombre(), usuarioId)) {
            throw new DuplicateResourceException(CodigoError.LABEL_DUPLICATE, "Ya existe una etiqueta con el nombre: " + etiquetaActualizada.getNombre());
        }

        etiquetaActual.setNombre(etiquetaActualizada.getNombre());
        etiquetaActual.setColorHex(etiquetaActualizada.getColorHex());
        validarEtiqueta(etiquetaActual);
        return etiquetaRepository.save(etiquetaActual);
    }

    /**
     * Elimina una etiqueta del usuario.
     */
    @Override
    @Transactional
    public void eliminarEtiqueta(Long etiquetaId, Long usuarioId) {
        log.info("Eliminando etiqueta con ID: {} Usuario ID: {}", etiquetaId, usuarioId);
        Etiqueta etiquetaExistente = obtenerEtiquetaPorIdYUsuarioId(etiquetaId, usuarioId);
        etiquetaRepository.delete(etiquetaExistente);
    }

    /**
     * Verifica si el usuario ya posee una etiqueta con el nombre indicado.
     */
    @Override
    public boolean existeEtiquetaPorNombreYUsuarioId(String nombre, Long usuarioId) {
        log.debug("Verificando existencia de etiqueta para Usuario ID: {}", usuarioId);
        return etiquetaRepository.existsByUsuarioIdAndNombre(usuarioId, nombre);
    }

    /**
     * Valida reglas de negocio de la etiqueta: nombre obligatorio/longitud y color Hex.
     *
     * @param etiqueta etiqueta a validar
     * @throws IllegalArgumentException si no cumple las reglas
     */
    private void validarEtiqueta(Etiqueta etiqueta) {
        String nombre = etiqueta.getNombre();
        if (nombre == null || nombre.trim().isEmpty()) {
            throw new IllegalArgumentException("El nombre de la etiqueta no puede estar vacío.");
        }

        if (nombre.length() > 60) {
            throw new IllegalArgumentException("El nombre de la etiqueta no puede exceder los 60 caracteres.");
        }

        String colorHex = etiqueta.getColorHex();
        if (colorHex == null || !COLOR_HEX_PATTERN.matcher(colorHex).matches()) {
            throw new IllegalArgumentException("El color hexadecimal de la etiqueta no es válido. Debe tener el formato #RRGGBB.");
        }
    }
}

