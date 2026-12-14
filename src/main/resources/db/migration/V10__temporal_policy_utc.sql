-- ===========================================
-- GTM - Política temporal global UTC (GTM-DB-004)
-- Las columnas de fecha/hora almacenan instantes UTC. No se transforman
-- valores históricos ambiguos de fechas de usuario; ver ADR-0007.
-- ===========================================
ALTER TABLE usuarios COMMENT = 'Fechas y auditoría almacenadas en UTC (GTM-DB-004)';
ALTER TABLE tareas COMMENT = 'fecha_vencimiento, created_at y updated_at en UTC (GTM-DB-004)';
ALTER TABLE refresh_tokens COMMENT = 'expires_at y created_at en UTC (GTM-DB-004)';
ALTER TABLE password_reset_tokens COMMENT = 'expires_at, used_at y created_at en UTC (GTM-DB-004)';
ALTER TABLE recordatorios COMMENT = 'programado_para, notificado_en, leido_en y created_at en UTC (GTM-DB-004)';
ALTER TABLE identidades_oauth COMMENT = 'created_at en UTC (GTM-DB-004)';
ALTER TABLE oauth_authorization_states COMMENT = 'expires_at, used_at y created_at en UTC (GTM-DB-004)';
ALTER TABLE adjuntos COMMENT = 'uploaded_at en UTC (GTM-DB-004)';
