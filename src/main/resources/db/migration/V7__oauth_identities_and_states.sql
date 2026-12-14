-- ===========================================
-- GTM - Identidades OAuth y estados de autorización PKCE
-- ===========================================
CREATE TABLE IF NOT EXISTS identidades_oauth (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    usuario_id BIGINT NOT NULL,
    provider VARCHAR(20) NOT NULL,
    provider_subject VARCHAR(191) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_idoauth_usuario FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE CASCADE,
    UNIQUE KEY uk_idoauth_provider_subject (provider, provider_subject),
    UNIQUE KEY uk_idoauth_usuario_provider (usuario_id, provider),
    INDEX idx_idoauth_usuario (usuario_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS oauth_authorization_states (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    state_hash CHAR(64) NOT NULL UNIQUE,
    provider VARCHAR(20) NOT NULL,
    code_verifier VARCHAR(128) NOT NULL,
    redirect_uri VARCHAR(500) NOT NULL,
    browser_binding_hash CHAR(64) NOT NULL,
    link_usuario_id BIGINT NULL,
    expires_at DATETIME NOT NULL,
    used_at DATETIME NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_oauthstate_usuario FOREIGN KEY (link_usuario_id) REFERENCES usuarios(id) ON DELETE CASCADE,
    INDEX idx_oauthstate_expira (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
