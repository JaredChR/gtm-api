package io.github.jaredmcc4.gtm.exception;

/**
 * Códigos estables del campo {@code codigo} en las respuestas de error (ADR-0009).
 * Son parte del contrato: se pueden añadir códigos nuevos, pero no renombrar ni
 * reutilizar los existentes. El texto de {@code message} no es contractual.
 */
public final class CodigoError {

    public static final String INVALID_REQUEST = "INVALID_REQUEST";
    public static final String VALIDATION_ERROR = "VALIDATION_ERROR";
    public static final String RESOURCE_NOT_FOUND = "RESOURCE_NOT_FOUND";
    public static final String LABEL_NOT_FOUND = "LABEL_NOT_FOUND";
    public static final String RESOURCE_CONFLICT = "RESOURCE_CONFLICT";
    public static final String RESOURCE_ACCESS_DENIED = "RESOURCE_ACCESS_DENIED";
    public static final String ACCESS_DENIED = "ACCESS_DENIED";
    public static final String CONCURRENT_MODIFICATION = "CONCURRENT_MODIFICATION";
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";
    public static final String PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE";
    public static final String RATE_LIMITED = "RATE_LIMITED";
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    public static final String SESSION_INVALID = "SESSION_INVALID";
    public static final String CSRF_INVALID = "CSRF_INVALID";
    public static final String AUTH_INVALID_CREDENTIALS = "AUTH_INVALID_CREDENTIALS";
    public static final String EMAIL_ALREADY_EXISTS = "EMAIL_ALREADY_EXISTS";
    public static final String CAPTCHA_FAILED = "CAPTCHA_FAILED";
    public static final String PASSWORD_CURRENT_INCORRECT = "PASSWORD_CURRENT_INCORRECT";
    public static final String PASSWORD_SAME_AS_CURRENT = "PASSWORD_SAME_AS_CURRENT";
    public static final String PASSWORD_TOO_SHORT = "PASSWORD_TOO_SHORT";
    public static final String ACCOUNT_DELETE_WRONG_PASSWORD = "ACCOUNT_DELETE_WRONG_PASSWORD";

    public static final String LABEL_DUPLICATE = "LABEL_DUPLICATE";

    public static final String TASK_DAILY_LIMIT_REACHED = "TASK_DAILY_LIMIT_REACHED";
    public static final String LABEL_LIMIT_REACHED = "LABEL_LIMIT_REACHED";
    public static final String ATTACHMENT_LIMIT_REACHED = "ATTACHMENT_LIMIT_REACHED";
    public static final String STORAGE_LIMIT_REACHED = "STORAGE_LIMIT_REACHED";
    public static final String SUBTASK_LIMIT_REACHED = "SUBTASK_LIMIT_REACHED";
    public static final String REMINDER_LIMIT_REACHED = "REMINDER_LIMIT_REACHED";

    public static final String OAUTH_STATE_INVALID = "OAUTH_STATE_INVALID";
    public static final String OAUTH_EMAIL_ACCOUNT_EXISTS = "OAUTH_EMAIL_ACCOUNT_EXISTS";
    public static final String OAUTH_IDENTITY_CONFLICT = "OAUTH_IDENTITY_CONFLICT";

    private CodigoError() {
    }
}
