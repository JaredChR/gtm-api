package io.github.jaredmcc4.gtm.exception;

import io.github.jaredmcc4.gtm.domain.Tarea;
import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("GTM-INT-006 - errores con código estable")
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    private static void assertError(ResponseEntity<ApiResponse<Void>> respuesta, HttpStatus estado, String codigo) {
        assertThat(respuesta.getStatusCode()).isEqualTo(estado);
        assertThat(respuesta.getBody()).isNotNull();
        assertThat(respuesta.getBody().getSuccess()).isFalse();
        assertThat(respuesta.getBody().getCodigo()).isEqualTo(codigo);
    }

    @Test
    @DisplayName("las excepciones de dominio usan su código por defecto")
    void codigosPorDefecto() {
        assertError(handler.handleResourceNotFound(new ResourceNotFoundException("x")),
                HttpStatus.NOT_FOUND, CodigoError.RESOURCE_NOT_FOUND);
        assertError(handler.handleDuplicateResource(new DuplicateResourceException("x")),
                HttpStatus.CONFLICT, CodigoError.RESOURCE_CONFLICT);
        assertError(handler.handleUnauthorized(new UnauthorizedException("x")),
                HttpStatus.UNAUTHORIZED, CodigoError.SESSION_INVALID);
        assertError(handler.handleIllegalArgument(new IllegalArgumentException("x")),
                HttpStatus.BAD_REQUEST, CodigoError.INVALID_REQUEST);
        assertError(handler.handleConcurrencyConflict(new ObjectOptimisticLockingFailureException(Tarea.class, 1L)),
                HttpStatus.CONFLICT, CodigoError.CONCURRENT_MODIFICATION);
        assertError(handler.handleMaxSizeException(new MaxUploadSizeExceededException(1L)),
                HttpStatus.PAYLOAD_TOO_LARGE, CodigoError.FILE_TOO_LARGE);
        assertError(handler.handleBadCredentials(new BadCredentialsException("x")),
                HttpStatus.UNAUTHORIZED, CodigoError.AUTH_INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("un código específico de la excepción prevalece sobre el genérico")
    void codigoEspecifico() {
        assertError(handler.handleDuplicateResource(
                        new DuplicateResourceException(CodigoError.LABEL_DUPLICATE, "x")),
                HttpStatus.CONFLICT, CodigoError.LABEL_DUPLICATE);
        assertError(handler.handleIllegalArgument(
                        new ReglaNegocioException(CodigoError.EMAIL_ALREADY_EXISTS, "x")),
                HttpStatus.BAD_REQUEST, CodigoError.EMAIL_ALREADY_EXISTS);
        assertError(handler.handleBadCredentials(
                        new CredencialesInvalidasException(CodigoError.ACCOUNT_DELETE_WRONG_PASSWORD, "x")),
                HttpStatus.UNAUTHORIZED, CodigoError.ACCOUNT_DELETE_WRONG_PASSWORD);
    }

    @Test
    @DisplayName("AccessDeniedException de Spring Security responde 403, no 500")
    void accesoDenegadoDeSpring() {
        assertError(handler.handleAccessDenied(new AccessDeniedException("x")),
                HttpStatus.FORBIDDEN, CodigoError.ACCESS_DENIED);
    }

    @Test
    @DisplayName("AuthenticationException de Spring Security responde 401")
    void autenticacionDeSpring() {
        assertError(handler.handleAuthenticationException(new InsufficientAuthenticationException("x")),
                HttpStatus.UNAUTHORIZED, CodigoError.SESSION_INVALID);
    }

    @Test
    @DisplayName("los manejadores de seguridad usan tipos de Spring Security, no de java.nio ni javax.naming")
    void tiposDeSeguridadCorrectos() {
        Class<?>[] tipos = Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .map(Method::getParameterTypes)
                .flatMap(Arrays::stream)
                .toArray(Class<?>[]::new);
        assertThat(tipos)
                .doesNotContain(java.nio.file.AccessDeniedException.class, javax.naming.AuthenticationException.class);
    }

    @Test
    @DisplayName("un NullPointerException es un error interno (500), no culpa del cliente")
    void nullPointerEsInterno() {
        assertError(handler.handleGenericException(new NullPointerException()),
                HttpStatus.INTERNAL_SERVER_ERROR, CodigoError.INTERNAL_ERROR);
        assertThat(Arrays.stream(GlobalExceptionHandler.class.getDeclaredMethods())
                .map(Method::getName)).doesNotContain("handleNullPointerException");
    }

    @Test
    @DisplayName("los mensajes internos no se exponen en el error 500")
    void errorInternoNoFiltraDetalle() {
        var respuesta = handler.handleGenericException(new IllegalStateException("/ruta/secreta"));
        assertThat(respuesta.getBody()).isNotNull();
        assertThat(respuesta.getBody().getMessage()).doesNotContain("/ruta/secreta");
    }
}
