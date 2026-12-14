-- ===========================================
-- GTM - Control optimista de edición de tareas
-- ===========================================
ALTER TABLE tareas
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
