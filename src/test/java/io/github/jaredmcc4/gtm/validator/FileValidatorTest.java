package io.github.jaredmcc4.gtm.validator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("FileValidator - Unit Tests")
class FileValidatorTest {

    @Test
    @DisplayName("Debe aceptar archivos válidos")
    void deberiaAceptarArchivoValido() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "doc.pdf",
                "application/pdf",
                "%PDF-1.7\ncontenido".getBytes()
        );

        assertThatCode(() -> FileValidator.validate(file)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Debe rechazar extensión o contenido que no coincide con el MIME")
    void deberiaRechazarSuplantacionDeTipo() {
        MockMultipartFile htmlComoPdf = new MockMultipartFile(
                "file", "doc.pdf", "application/pdf", "<html>no</html>".getBytes());
        assertThatThrownBy(() -> FileValidator.validate(htmlComoPdf))
                .isInstanceOf(IllegalArgumentException.class);

        MockMultipartFile svg = new MockMultipartFile(
                "file", "grafico.svg", "image/svg+xml", "<svg></svg>".getBytes());
        assertThatThrownBy(() -> FileValidator.validate(svg))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tipo de archivo");
    }

    @Test
    @DisplayName("Debe rechazar archivo vacío")
    void deberiaRechazarArchivoVacio() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "vacio.pdf",
                "application/pdf",
                new byte[0]
        );

        assertThatThrownBy(() -> FileValidator.validate(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("vac");
    }

    @Test
    @DisplayName("Acepta 8 MB exactos y rechaza un byte adicional")
    void deberiaAplicarLimiteDecimal() {
        byte[] contenido = new byte[8_000_000];
        System.arraycopy("%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, contenido, 0, 5);
        var limite = new MockMultipartFile("file", "doc.pdf", "application/pdf", contenido);
        var exceso = new MockMultipartFile("file", "doc.pdf", "application/pdf",
                java.util.Arrays.copyOf(contenido, contenido.length + 1));

        assertThatCode(() -> FileValidator.validate(limite)).doesNotThrowAnyException();
        assertThatThrownBy(() -> FileValidator.validate(exceso))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("8 MB");
    }

    @Test
    @DisplayName("Debe rechazar tipos de archivo no permitidos")
    void deberiaRechazarTipoNoPermitido() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "script.sh",
                "application/x-sh",
                "echo test".getBytes()
        );

        assertThatThrownBy(() -> FileValidator.validate(file))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("tipo de archivo");
    }

    @Test
    @DisplayName("Debe aceptar formatos académicos con firma válida")
    void deberiaAceptarFormatosValidos() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1};
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1};
        byte[] webp = {'R', 'I', 'F', 'F', 1, 2, 3, 4, 'W', 'E', 'B', 'P', 1};
        byte[] office = {'P', 'K', 3, 4, 1};

        assertThatCode(() -> FileValidator.validate(new MockMultipartFile("file", "imagen.png", "image/png", png)))
                .doesNotThrowAnyException();
        assertThatCode(() -> FileValidator.validate(new MockMultipartFile("file", "foto.JPG", "image/jpeg", jpeg)))
                .doesNotThrowAnyException();
        assertThatCode(() -> FileValidator.validate(new MockMultipartFile("file", "grafico.webp", "image/webp", webp)))
                .doesNotThrowAnyException();
        assertThatCode(() -> FileValidator.validate(new MockMultipartFile(
                "file", "apuntes.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", office)))
                .doesNotThrowAnyException();
        assertThatCode(() -> FileValidator.validate(new MockMultipartFile("file", "notas.txt", "text/plain", "hola".getBytes())))
                .doesNotThrowAnyException();
        assertThatCode(() -> FileValidator.validate(new MockMultipartFile("file", "datos.csv", "text/csv", "a,b\n1,2".getBytes())))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Debe rechazar contenido, extensión o nombre inválidos")
    void deberiaRechazarCasosInvalidos() {
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "doc.txt", "application/pdf", "%PDF-1.7".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("extensión");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "../doc.pdf", "application/pdf", "%PDF-1.7".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("nombre");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "imagen.png", "image/png", "no-png".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("PNG");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "foto.jpg", "image/jpeg", "no-jpeg".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JPEG");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "grafico.webp", "image/webp", "no-webp".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("WebP");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile(
                "file", "doc.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "no-office".getBytes())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ofimático");
        assertThatThrownBy(() -> FileValidator.validate(new MockMultipartFile("file", "notas.txt", "text/plain", new byte[]{'a', 0, 'b'})))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("binarios");
    }
}
