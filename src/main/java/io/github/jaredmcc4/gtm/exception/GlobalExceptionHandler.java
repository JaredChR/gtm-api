package io.github.jaredmcc4.gtm.exception;

import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import jakarta.persistence.OptimisticLockException;
import jakarta.validation.ConstraintViolationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;

import java.util.HashMap;
import java.util.Map;

/**
 * Maneja excepciones de forma centralizada. Cada error incluye un
 * {@link CodigoError} estable (ADR-0009). Los logs no incluyen datos
 * personales ni valores enviados por el cliente.
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static String codigo(Exception ex, String porDefecto) {
        if (ex instanceof ErrorConCodigo conCodigo && conCodigo.getCodigo() != null) {
            return conCodigo.getCodigo();
        }
        return porDefecto;
    }

    private static ResponseEntity<ApiResponse<Void>> error(HttpStatus estado, String codigo, String mensaje,
                                                          Object detalles) {
        return ResponseEntity.status(estado).body(ApiResponse.error(codigo, mensaje, detalles));
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ApiResponse<Void>> handleResourceNotFound(ResourceNotFoundException ex) {
        log.warn("Recurso no encontrado");
        return error(HttpStatus.NOT_FOUND, codigo(ex, CodigoError.RESOURCE_NOT_FOUND), ex.getMessage(), null);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiResponse<Void>> handleIllegalArgument(IllegalArgumentException ex) {
        log.warn("Solicitud con argumento inválido");
        return error(HttpStatus.BAD_REQUEST, codigo(ex, CodigoError.INVALID_REQUEST), ex.getMessage(), null);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidationErrors(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = error instanceof FieldError fieldError ? fieldError.getField() : error.getObjectName();
            errors.put(fieldName, error.getDefaultMessage());
        });

        log.warn("Solicitud con errores de validación en {} campo(s)", errors.size());
        return error(HttpStatus.BAD_REQUEST, CodigoError.VALIDATION_ERROR, "Errores de validación", errors);
    }

    @ExceptionHandler(NumberFormatException.class)
    public ResponseEntity<ApiResponse<Void>> handleNumberFormatException(NumberFormatException ex) {
        log.warn("Formato numérico inválido en la solicitud");
        return error(HttpStatus.BAD_REQUEST, CodigoError.INVALID_REQUEST,
                "Formato de número inválido en la petición", null);
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, TypeMismatchException.class,
            MultipartException.class, ConstraintViolationException.class})
    public ResponseEntity<ApiResponse<Void>> handleSolicitudInvalida(Exception ex) {
        // El lector de JSON envuelve el límite que se alcanza a mitad de la lectura.
        for (Throwable causa = ex.getCause(); causa != null; causa = causa.getCause()) {
            if (causa instanceof CuerpoDemasiadoGrandeException demasiadoGrande) {
                return handleCuerpoDemasiadoGrande(demasiadoGrande);
            }
        }
        log.warn("Solicitud inválida: {}", ex.getClass().getSimpleName());
        return error(HttpStatus.BAD_REQUEST, CodigoError.INVALID_REQUEST, "La solicitud no es válida.", null);
    }

    /** Dos solicitudes simultáneas pueden superar la comprobación previa; decide la restricción única. */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleIntegridad(DataIntegrityViolationException ex) {
        log.warn("Restricción de integridad rechazada por la base de datos");
        return error(HttpStatus.CONFLICT, CodigoError.RESOURCE_CONFLICT,
                "Los datos entran en conflicto con otros existentes.", null);
    }

    @ExceptionHandler(CuerpoDemasiadoGrandeException.class)
    public ResponseEntity<ApiResponse<Void>> handleCuerpoDemasiadoGrande(CuerpoDemasiadoGrandeException ex) {
        log.warn("Solicitud rechazada por tamaño");
        return error(HttpStatus.CONTENT_TOO_LARGE, CodigoError.PAYLOAD_TOO_LARGE, ex.getMessage(), null);
    }

    @ExceptionHandler(DemasiadasSolicitudesException.class)
    public ResponseEntity<ApiResponse<Void>> handleDemasiadasSolicitudes(DemasiadasSolicitudesException ex) {
        log.warn("Límite de intentos por cuenta alcanzado");
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(ex.getSegundosDeEspera()))
                .body(ApiResponse.error(CodigoError.RATE_LIMITED, ex.getMessage(), null));
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
        // Errores de protocolo de Spring MVC (404, 405, 415, parámetros ausentes…).
        if (ex instanceof ErrorResponse deSpring && deSpring.getStatusCode().is4xxClientError()) {
            log.warn("Solicitud rechazada: {}", ex.getClass().getSimpleName());
            String codigo = deSpring.getStatusCode().value() == HttpStatus.NOT_FOUND.value()
                    ? CodigoError.RESOURCE_NOT_FOUND
                    : CodigoError.INVALID_REQUEST;
            return ResponseEntity.status(deSpring.getStatusCode()).headers(deSpring.getHeaders())
                    .body(ApiResponse.error(codigo, "La solicitud no es válida.", null));
        }
        log.error("Error interno del servidor: {}", ex.getClass().getSimpleName());
        return error(HttpStatus.INTERNAL_SERVER_ERROR, CodigoError.INTERNAL_ERROR, "Error interno del servidor", null);
    }

    @ExceptionHandler(UnauthorizedException.class)
    public ResponseEntity<ApiResponse<Void>> handleUnauthorized(UnauthorizedException ex) {
        log.warn("Acceso no autorizado");
        return error(HttpStatus.UNAUTHORIZED, codigo(ex, CodigoError.SESSION_INVALID), ex.getMessage(), null);
    }

    @ExceptionHandler({ObjectOptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ApiResponse<Void>> handleConcurrencyConflict(Exception ex) {
        log.warn("Conflicto de edición concurrente: {}", ex.getClass().getSimpleName());
        return error(HttpStatus.CONFLICT, CodigoError.CONCURRENT_MODIFICATION,
                "El recurso fue modificado por otra sesión. Recarga e intenta de nuevo.", null);
    }

    @ExceptionHandler(DuplicateResourceException.class)
    public ResponseEntity<ApiResponse<Void>> handleDuplicateResource(DuplicateResourceException ex) {
        log.warn("Recurso duplicado");
        return error(HttpStatus.CONFLICT, codigo(ex, CodigoError.RESOURCE_CONFLICT), ex.getMessage(), null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxSizeException(MaxUploadSizeExceededException ex) {
        log.warn("Carga rechazada por superar el tamaño máximo");
        return error(HttpStatus.PAYLOAD_TOO_LARGE, CodigoError.FILE_TOO_LARGE,
                "La carga es demasiado grande. El máximo por archivo es de 8 MB.", null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthenticationException(AuthenticationException ex) {
        log.warn("Error de autenticación: {}", ex.getClass().getSimpleName());
        return error(HttpStatus.UNAUTHORIZED, codigo(ex, CodigoError.SESSION_INVALID), "Error de autenticación", null);
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiResponse<Void>> handleBadCredentials(BadCredentialsException ex) {
        log.warn("Credenciales inválidas");
        return error(HttpStatus.UNAUTHORIZED, codigo(ex, CodigoError.AUTH_INVALID_CREDENTIALS),
                "Datos incorrectos.", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException ex) {
        log.warn("Acceso denegado");
        return error(HttpStatus.FORBIDDEN, CodigoError.ACCESS_DENIED,
                "No cuenta con el permiso para acceder al recurso.", null);
    }
}
