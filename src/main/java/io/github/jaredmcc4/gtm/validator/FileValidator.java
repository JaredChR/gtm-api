package io.github.jaredmcc4.gtm.validator;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Valida archivos académicos por tamaño, extensión, MIME declarado y
 * contenido binario mínimo. Los formatos activos (SVG, HTML, JS) se rechazan.
 */
public final class FileValidator {

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/vnd.oasis.opendocument.spreadsheet",
            "application/vnd.oasis.opendocument.text",
            "application/vnd.oasis.opendocument.presentation",
            "text/plain",
            "text/csv",
            "image/jpeg",
            "image/png",
            "image/webp"
    );

    private static final Map<String, Set<String>> ALLOWED_EXTENSIONS_BY_MIME = Map.ofEntries(
            Map.entry("application/pdf", Set.of("pdf")),
            Map.entry("application/vnd.openxmlformats-officedocument.presentationml.presentation", Set.of("pptx")),
            Map.entry("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", Set.of("xlsx")),
            Map.entry("application/vnd.openxmlformats-officedocument.wordprocessingml.document", Set.of("docx")),
            Map.entry("application/vnd.oasis.opendocument.spreadsheet", Set.of("ods")),
            Map.entry("application/vnd.oasis.opendocument.text", Set.of("odt")),
            Map.entry("application/vnd.oasis.opendocument.presentation", Set.of("odp")),
            Map.entry("text/plain", Set.of("txt")),
            Map.entry("text/csv", Set.of("csv")),
            Map.entry("image/jpeg", Set.of("jpg", "jpeg")),
            Map.entry("image/png", Set.of("png")),
            Map.entry("image/webp", Set.of("webp"))
    );

    private static final long MAX_SIZE = 10 * 1024 * 1024;

    private FileValidator() {
    }

    public static void validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("El archivo está vacío.");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new IllegalArgumentException("El archivo excede el tamaño máximo permitido de 10MB.");
        }

        String mime = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (!ALLOWED_MIME_TYPES.contains(mime)) {
            throw new IllegalArgumentException("El tipo de archivo no está permitido.");
        }

        String nombre = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        if (nombre.isEmpty() || nombre.contains("/") || nombre.contains("\\") || nombre.contains("..") || nombre.contains("\0")) {
            throw new IllegalArgumentException("El nombre del archivo no es válido.");
        }
        String extension = extensionOf(nombre);
        if (!ALLOWED_EXTENSIONS_BY_MIME.get(mime).contains(extension)) {
            throw new IllegalArgumentException("La extensión no coincide con el tipo de archivo.");
        }

        validarContenido(file, mime);
    }

    private static String extensionOf(String nombre) {
        int dot = nombre.lastIndexOf('.');
        if (dot <= 0 || dot == nombre.length() - 1) {
            return "";
        }
        return nombre.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static void validarContenido(MultipartFile file, String mime) {
        try (InputStream input = file.getInputStream()) {
            byte[] header = input.readNBytes(512);
            if (header.length == 0) {
                throw new IllegalArgumentException("El archivo está vacío.");
            }
            boolean office = mime.contains("openxmlformats") || mime.contains("opendocument");
            boolean pdf = "application/pdf".equals(mime);
            boolean jpeg = "image/jpeg".equals(mime);
            boolean png = "image/png".equals(mime);
            boolean webp = "image/webp".equals(mime);
            boolean text = "text/plain".equals(mime) || "text/csv".equals(mime);

            if (pdf && !startsWith(header, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
                throw new IllegalArgumentException("El contenido no corresponde a un PDF.");
            }
            if (png && !startsWith(header, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A})) {
                throw new IllegalArgumentException("El contenido no corresponde a una imagen PNG.");
            }
            if (jpeg && !startsWith(header, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
                throw new IllegalArgumentException("El contenido no corresponde a una imagen JPEG.");
            }
            if (webp && !(header.length >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                    && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P')) {
                throw new IllegalArgumentException("El contenido no corresponde a una imagen WebP.");
            }
            if (office && !(header.length >= 2 && header[0] == 'P' && header[1] == 'K')) {
                throw new IllegalArgumentException("El contenido no corresponde a un documento ofimático.");
            }
            if (text && java.util.Arrays.stream(toUnsigned(header)).anyMatch(b -> b == 0)) {
                throw new IllegalArgumentException("El archivo de texto contiene datos binarios.");
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer el archivo.");
        }
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static int[] toUnsigned(byte[] data) {
        int[] result = new int[data.length];
        for (int i = 0; i < data.length; i++) {
            result[i] = data[i] & 0xFF;
        }
        return result;
    }
}
