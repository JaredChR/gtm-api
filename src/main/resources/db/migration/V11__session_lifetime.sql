-- ADR-0011. V1 usa UUID; v2 almacena un hash hexadecimal de 64 caracteres.
ALTER TABLE refresh_tokens ADD COLUMN session_started_at DATETIME(6) NULL;

SET @previous_time_zone = @@session.time_zone;
SET SESSION time_zone = '+00:00';
UPDATE refresh_tokens
SET session_started_at = created_at,
    expires_at = LEAST(expires_at, created_at + INTERVAL 14 DAY)
WHERE CHAR_LENGTH(token) = 64 AND revoked = 0 AND expires_at > UTC_TIMESTAMP();
SET SESSION time_zone = @previous_time_zone;
