package io.github.jaredmcc4.gtm.controller;

import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import io.github.jaredmcc4.gtm.exception.CodigoError;
import io.github.jaredmcc4.gtm.exception.CuerpoDemasiadoGrandeException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Acota el cuerpo de las solicitudes sin archivos: Tomcat no limita los JSON y
 * uno desmesurado, incluso sin sesión, agotaría la memoria al deserializarlo.
 * Las cargas multipart tienen su propio límite en {@code spring.servlet.multipart}.
 */
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
@RequiredArgsConstructor
public class RequestSizeFilter extends OncePerRequestFilter {

    static final long MAX_BYTES = 256 * 1024L;

    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String tipo = request.getContentType();
        return tipo != null && tipo.regionMatches(true, 0, "multipart/", 0, "multipart/".length());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (request.getContentLengthLong() > MAX_BYTES) {
            response.setStatus(HttpServletResponse.SC_REQUEST_ENTITY_TOO_LARGE);
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(), ApiResponse.error(
                    CodigoError.PAYLOAD_TOO_LARGE, CuerpoDemasiadoGrandeException.MENSAJE, null));
            return;
        }
        // Con Transfer-Encoding: chunked el tamaño solo se conoce al leer.
        filterChain.doFilter(request.getContentLengthLong() < 0 ? new SolicitudAcotada(request) : request, response);
    }

    private static final class SolicitudAcotada extends HttpServletRequestWrapper {

        private ServletInputStream entrada;

        SolicitudAcotada(HttpServletRequest request) {
            super(request);
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (entrada == null) {
                entrada = new EntradaAcotada(super.getInputStream());
            }
            return entrada;
        }
    }

    @RequiredArgsConstructor
    private static final class EntradaAcotada extends ServletInputStream {

        private final ServletInputStream origen;
        private long leidos;

        private int contar(int cantidad) {
            if (cantidad > 0) {
                leidos += cantidad;
                if (leidos > MAX_BYTES) {
                    throw new CuerpoDemasiadoGrandeException();
                }
            }
            return cantidad;
        }

        @Override
        public int read() throws IOException {
            int dato = origen.read();
            contar(dato < 0 ? 0 : 1);
            return dato;
        }

        @Override
        public int read(byte[] destino, int inicio, int largo) throws IOException {
            return contar(origen.read(destino, inicio, largo));
        }

        @Override
        public boolean isFinished() {
            return origen.isFinished();
        }

        @Override
        public boolean isReady() {
            return origen.isReady();
        }

        @Override
        public void setReadListener(ReadListener oyente) {
            origen.setReadListener(oyente);
        }
    }
}