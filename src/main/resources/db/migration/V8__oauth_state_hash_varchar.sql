-- ===========================================
-- GTM - Alinear tipos de hashes OAuth con el mapeo JPA (VARCHAR)
-- ===========================================
ALTER TABLE oauth_authorization_states
    MODIFY COLUMN state_hash VARCHAR(64) NOT NULL,
    MODIFY COLUMN browser_binding_hash VARCHAR(64) NOT NULL;
