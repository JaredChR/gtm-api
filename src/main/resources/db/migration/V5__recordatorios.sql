-- ===========================================
-- GTM - Recordatorios internos por tarea
-- ===========================================
CREATE TABLE IF NOT EXISTS recordatorios (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    tarea_id BIGINT NOT NULL,
    programado_para DATETIME NOT NULL,
    estado VARCHAR(20) NOT NULL DEFAULT 'PENDIENTE',
    notificado_en DATETIME NULL,
    leido_en DATETIME NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_recordatorio_tarea FOREIGN KEY (tarea_id) REFERENCES tareas(id) ON DELETE CASCADE,
    INDEX idx_recordatorios_tarea (tarea_id),
    INDEX idx_recordatorios_estado_programado (estado, programado_para)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
