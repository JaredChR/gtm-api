-- ===========================================
-- GTM - Alinear token_hash de recuperación con el mapeo JPA (VARCHAR)
-- ===========================================
ALTER TABLE password_reset_tokens
    MODIFY COLUMN token_hash VARCHAR(64) NOT NULL;
