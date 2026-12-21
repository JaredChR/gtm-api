package io.github.jaredmcc4.gtm.exception;

import io.github.jaredmcc4.gtm.dto.response.ApiResponse;
import jakarta.persistence.OptimisticLockException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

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

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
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
