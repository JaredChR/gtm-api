-- ===========================================
-- GTM - Endurecimiento de datos iniciales e índices
-- Migración incremental: no modifica V1 ni V2.
-- ===========================================

-- La cuenta administrativa sembrada por V2 deja de ser utilizable.
-- Se conserva la fila para no romper relaciones históricas ni datos legítimos.
UPDATE usuarios u
JOIN usuarios_roles ur ON ur.usuario_id = u.id
JOIN roles r ON r.id = ur.role_id
SET u.enabled = 0,
    u.password_hash = CONCAT('disabled$', SHA2(RAND(), 256))
WHERE u.email = 'admin@example.com'
  AND u.nombre_visible = 'GTM_ADMIN'
  AND r.name = 'ADMIN';

-- Índices redundantes cubiertos por restricciones UNIQUE.
DROP INDEX idx_roles_name ON roles;
DROP INDEX idx_usuarios_email ON usuarios;
DROP INDEX idx_rt_token ON refresh_tokens;

-- Índices compuestos justificados por agenda, vencimientos y listado paginado.
CREATE INDEX idx_tareas_usuario_estado_vencimiento
    ON tareas (usuario_id, estado, fecha_vencimiento);
CREATE INDEX idx_tareas_usuario_created_id
    ON tareas (usuario_id, created_at, id);
