-- feature 54: la IA no escribe donde el servidor no puede garantizar el solo lectura de la sesion (SQL Server, tunel HTTP);
-- con 1 se permite (con su pregunta de siempre)
ALTER TABLE `app_ai_config` ADD COLUMN `is_write_without_session_guard` INTEGER NOT NULL DEFAULT 0
