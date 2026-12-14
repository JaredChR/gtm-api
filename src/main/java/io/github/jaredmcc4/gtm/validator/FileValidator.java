package io.github.jaredmcc4.gtm.validator;

import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Valida archivos académicos por tamaño, extensión, MIME declarado y
 * contenido binario mínimo. Los formatos activos (SVG, HTML, JS) se rechazan.
 */
public final class FileValidator {

    private static final String PDF = "application/pdf";
    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String XLSX = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final String PPTX = "application/vnd.openxmlformats-officedocument.presentationml.presentation";
    private static final String ODT = "application/vnd.oasis.opendocument.text";
    private static final String ODS = "application/vnd.oasis.opendocument.spreadsheet";
    private static final String ODP = "application/vnd.oasis.opendocument.presentation";
    private static final String TXT = "text/plain";
    private static final String CSV = "text/csv";
    private static final String JPEG = "image/jpeg";
    private static final String PNG = "image/png";
    private static final String WEBP = "image/webp";
    private static final String OFFICE_PREFIX = "application/vnd.";
    private static final int MAX_HEADER_BYTES = 512;
    private static final long MAX_SIZE = 10L * 1024 * 1024;

    private static final Set<String> ALLOWED_MIME_TYPES = Set.of(
            PDF, DOCX, XLSX, PPTX, ODT, ODS, ODP, TXT, CSV, JPEG, PNG, WEBP
    );

    private static final Map<String, Set<String>> ALLOWED_EXTENSIONS_BY_MIME = Map.ofEntries(
            Map.entry(PDF, Set.of("pdf")),
            Map.entry(PPTX, Set.of("pptx")),
            Map.entry(XLSX, Set.of("xlsx")),
            Map.entry(DOCX, Set.of("docx")),
            Map.entry(ODS, Set.of("ods")),
            Map.entry(ODT, Set.of("odt")),
            Map.entry(ODP, Set.of("odp")),
            Map.entry(TXT, Set.of("txt")),
            Map.entry(CSV, Set.of("csv")),
            Map.entry(JPEG, Set.of("jpg", "jpeg")),
            Map.entry(PNG, Set.of("png")),
            Map.entry(WEBP, Set.of("webp"))
    );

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
            byte[] header = input.readNBytes(MAX_HEADER_BYTES);
            if (header.length == 0) {
                throw new IllegalArgumentException("El archivo está vacío.");
            }
            if (PDF.equals(mime)) {
                validarPdf(header);
            } else if (PNG.equals(mime)) {
                validarPng(header);
            } else if (JPEG.equals(mime)) {
                validarJpeg(header);
            } else if (WEBP.equals(mime)) {
                validarWebp(header);
            } else if (mime.startsWith(OFFICE_PREFIX)) {
                validarOffice(header);
            } else if (TXT.equals(mime) || CSV.equals(mime)) {
                validarTexto(header);
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("No se pudo leer el archivo.");
        }
    }

    private static void validarPdf(byte[] header) {
        if (!startsWith(header, "%PDF-".getBytes(StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("El contenido no corresponde a un PDF.");
        }
    }

    private static void validarPng(byte[] header) {
        byte[] signature = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};
        if (!startsWith(header, signature)) {
            throw new IllegalArgumentException("El contenido no corresponde a una imagen PNG.");
        }
    }

    private static void validarJpeg(byte[] header) {
        if (!startsWith(header, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF})) {
            throw new IllegalArgumentException("El contenido no corresponde a una imagen JPEG.");
        }
    }

    private static void validarWebp(byte[] header) {
        boolean riff = header.length >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
        if (!riff) {
            throw new IllegalArgumentException("El contenido no corresponde a una imagen WebP.");
        }
    }

    private static void validarOffice(byte[] header) {
        if (!(header.length >= 2 && header[0] == 'P' && header[1] == 'K')) {
            throw new IllegalArgumentException("El contenido no corresponde a un documento ofimático.");
        }
    }

    private static void validarTexto(byte[] header) {
        if (Arrays.stream(toUnsigned(header)).anyMatch(b -> b == 0)) {
            throw new IllegalArgumentException("El archivo de texto contiene datos binarios.");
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
