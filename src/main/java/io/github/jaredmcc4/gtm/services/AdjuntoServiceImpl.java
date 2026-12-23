package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.domain.Adjunto;
import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.exception.AlmacenamientoException;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.ResourceNotFoundException;
import io.github.jaredmcc4.gtm.exception.UnauthorizedException;
import io.github.jaredmcc4.gtm.repository.AdjuntoRepository;
import io.github.jaredmcc4.gtm.validator.FileValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

/**
 * Implementacion de {@link AdjuntoService} que gestiona almacenamiento local
 * de archivos y conserva la referencia en base de datos.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdjuntoServiceImpl implements AdjuntoService {

    private final AdjuntoRepository adjuntoRepository;
    private final TareaService tareaService;
    private final LimitesUsoService limitesUsoService;

    @Value("${app.upload.dir}")
    private String uploadDir;

    /**
     * Guarda el archivo fisico, genera nombre unico y persiste el adjunto vinculado a la tarea.
     */
    @Override
    @Transactional
    public Adjunto subirAdjunto(Long tareaId, MultipartFile file, Long usuarioId) {
        log.info("Subiendo adjunto para tarea ID: {} y usuario ID: {}", tareaId, usuarioId);

        FileValidator.validate(file);

        limitesUsoService.bloquearCuenta(usuarioId);
        Tarea tarea = tareaService.obtenerTareaPorIdYUsuarioId(tareaId, usuarioId);
        limitesUsoService.verificarNuevoAdjunto(tareaId);

        String nombreArchivo = generarNombreUnico(file.getOriginalFilename());
        Path directorioUsuario = directorioBase().resolve(usuarioId.toString()).normalize();
        Path rutaDestino = directorioUsuario.resolve(nombreArchivo).normalize();
        if (!rutaDestino.startsWith(directorioBase())) {
            throw new IllegalArgumentException("Ruta de almacenamiento no permitida.");
        }

        try {
            Files.createDirectories(directorioUsuario);
            Files.copy(file.getInputStream(), rutaDestino, StandardCopyOption.REPLACE_EXISTING);

            Adjunto adjunto = Adjunto.builder()
                    .tarea(tarea)
                    .nombre(file.getOriginalFilename())
                    .mimeType(file.getContentType())
                    .sizeBytes(file.getSize())
                    .path(rutaDestino.toString())
                    .build();

            return adjuntoRepository.save(adjunto);

        } catch (IOException e) {
            borrarSiExiste(rutaDestino);
            log.error("Error al guardar el archivo adjunto: {}", e.getClass().getSimpleName());
            throw new AlmacenamientoException("Error al guardar el archivo", e);
        } catch (RuntimeException e) {
            borrarSiExiste(rutaDestino);
            throw e;
        }
    }

    /**
     * Lista los adjuntos de una tarea, validando propiedad del usuario.
     */
    @Override
    public List<Adjunto> mostrarAdjuntos(Long tareaId, Long usuarioId) {
        log.debug("Mostrando adjuntos para tarea ID: {} Usuario ID: {}", tareaId, usuarioId);
        tareaService.obtenerTareaPorIdYUsuarioId(tareaId, usuarioId);
        return adjuntoRepository.findByTareaId(tareaId);
    }

    /**
     * Elimina el archivo fisico y la referencia en base de datos.
     */
    @Override
    @Transactional
    public void eliminarAdjunto(Long adjuntoId, Long usuarioId) {
        log.info("Eliminando adjunto ID: {} Usuario ID: {}", adjuntoId, usuarioId);
        Adjunto adjunto = obtenerAdjuntoPorId(adjuntoId, usuarioId);

        Path ruta = resolverRutaAlmacenada(adjunto.getPath());
        try {
            Files.deleteIfExists(ruta);
            adjuntoRepository.delete(adjunto);
        } catch (IOException e) {
            log.error("Error al eliminar el archivo adjunto: {}", e.getClass().getSimpleName());
            throw new AlmacenamientoException("Error al eliminar el archivo", e);
        }
    }

    /**
     * Devuelve el recurso binario del adjunto, validando que pertenezca al usuario.
     */
    @Override
    public Resource descargarAdjunto(Long adjuntoId, Long usuarioId) {
        log.debug("Descargando adjunto con ID: {} Usuario ID: {}", adjuntoId, usuarioId);

        Adjunto adjunto = obtenerAdjuntoPorId(adjuntoId, usuarioId);

        Path ruta = resolverRutaAlmacenada(adjunto.getPath());
        try {
            Resource resource = new UrlResource(ruta.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }
            throw new ResourceNotFoundException("El archivo no existe o no puede ser leído.");
        } catch (MalformedURLException e) {
            log.error("Error al preparar la descarga del adjunto: {}", e.getClass().getSimpleName());
            throw new AlmacenamientoException("Error al descargar el archivo", e);
        }
    }

    /**
     * Obtiene un adjunto y valida la propiedad del usuario.
     */
    @Override
    public Adjunto obtenerAdjuntoPorId(Long adjuntoId, Long usuarioId) {
        log.debug("Obteniendo adjunto con ID: {} Usuario ID: {}", adjuntoId, usuarioId);

        Adjunto adjunto = adjuntoRepository.findById(adjuntoId)
                .orElseThrow(() -> new ResourceNotFoundException("Adjunto no encontrado."));

        if (!adjunto.getTarea().getUsuario().getId().equals(usuarioId)) {
            throw new UnauthorizedException(CodigoError.RESOURCE_ACCESS_DENIED, "No tiene permiso para acceder al recurso.");
        }

        return adjunto;
    }

    /**
     * Crea un nombre unico conservando la extension del archivo original.
     *
     * @param nombreOriginal nombre recibido
     * @return nuevo nombre con UUID
     */
    private String generarNombreUnico(String nombreOriginal) {
        String extension = "";
        if (nombreOriginal != null) {
            int ultimo = nombreOriginal.lastIndexOf('.');
            if (ultimo > 0) {
                String candidata = nombreOriginal.substring(ultimo);
                if (candidata.matches("\\.[A-Za-z0-9]{1,10}")) {
                    extension = candidata.toLowerCase(java.util.Locale.ROOT);
                }
            }
        }
        return UUID.randomUUID() + extension;
    }

    private Path directorioBase() {
        return Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    private Path resolverRutaAlmacenada(String path) {
        if (path == null || path.isBlank()) {
            throw new ResourceNotFoundException("El archivo no existe o no puede ser leído.");
        }
        Path ruta = Paths.get(path).toAbsolutePath().normalize();
        if (!ruta.startsWith(directorioBase())) {
            throw new ResourceNotFoundException("El archivo no existe o no puede ser leído.");
        }
        return ruta;
    }

    private void borrarSiExiste(Path ruta) {
        try {
            Files.deleteIfExists(ruta);
        } catch (IOException ignored) {
            // La compensación no debe ocultar el error original.
        }
    }
}

