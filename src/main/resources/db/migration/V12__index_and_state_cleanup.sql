-- SEC-012. Índices medidos con sys.schema_redundant_indexes y EXPLAIN ANALYZE en MySQL 8.4.

-- Prefijos de idx_tareas_usuario_estado_vencimiento y uk_idoauth_usuario_provider.
ALTER TABLE tareas DROP INDEX idx_tareas_user_estado;
ALTER TABLE identidades_oauth DROP INDEX idx_idoauth_usuario;

-- Toda consulta de tareas filtra por usuario: estos índices globales solo encarecen la escritura.
ALTER TABLE tareas DROP INDEX idx_tareas_created;
ALTER TABLE usuarios DROP INDEX idx_usuarios_enabled;

-- Calendario y próximos vencimientos: usuario + rango de fechas, ya ordenado.
ALTER TABLE tareas
    DROP INDEX idx_tareas_vencimiento,
    ADD INDEX idx_tareas_usuario_vencimiento (usuario_id, fecha_vencimiento);

-- tareas usa ENUM; recordatorios admitía cualquier texto en su estado.
ALTER TABLE recordatorios
    ADD CONSTRAINT chk_recordatorio_estado
        CHECK (estado IN ('PENDIENTE', 'NOTIFICADO', 'LEIDO', 'CANCELADO'));