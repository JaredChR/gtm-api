package io.github.jaredmcc4.gtm.config;

/**
 * Los adjuntos se almacenan fuera de recursos estáticos y solo se sirven
 * mediante /api/v2/adjuntos/{id}/descargar tras validar propiedad. No se
 * registra ningún handler público /uploads/**.
 */
public final class FileUploadConfig {
    private FileUploadConfig() {
    }
}
