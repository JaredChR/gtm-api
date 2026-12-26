package io.github.jaredmcc4.gtm.services;

import io.github.jaredmcc4.gtm.util.TrasConfirmar;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Borra del disco los archivos de adjuntos eliminados (ADR-0003). Se hace tras
 * confirmar la transacción: si se revierte, las filas conservan su archivo.
 */
@Slf4j
@Component
public class ArchivosAdjuntos {

    @Value("${app.upload.dir}")
    private String uploadDir;

    public void borrarTrasConfirmar(List<String> rutas) {
        if (!rutas.isEmpty()) {
            TrasConfirmar.ejecutar(() -> rutas.forEach(this::borrar));
        }
    }

    /** Llamar antes de escribir el archivo: cubre también un fallo al confirmar. */
    public void borrarSiSeRevierte(String ruta) {
        TrasConfirmar.compensarSiSeRevierte(() -> borrar(ruta));
    }

    private void borrar(String ruta) {
        if (ruta == null || ruta.isBlank()) {
            return;
        }
        try {
            Path base = Paths.get(uploadDir).toAbsolutePath().normalize();
            Path archivo = Paths.get(ruta).toAbsolutePath().normalize();
            if (archivo.startsWith(base)) {
                Files.deleteIfExists(archivo);
            }
        } catch (IOException | RuntimeException e) {
            log.warn("No se pudo eliminar un archivo adjunto: {}", e.getClass().getSimpleName());
        }
    }
}