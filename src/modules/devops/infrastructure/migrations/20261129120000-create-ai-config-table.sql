-- feature 54: configuracion de la IA (una sola fila, id = 1); la api key va cifrada como las contraseñas
CREATE TABLE IF NOT EXISTS `app_ai_config` (
    `id` INTEGER PRIMARY KEY CHECK (`id` = 1),
    `provider` VARCHAR(20) NOT NULL DEFAULT 'openai',
    `base_url` VARCHAR(255) NOT NULL DEFAULT 'https://api.openai.com/v1',
    `api_key` TEXT NOT NULL DEFAULT '',
    `model` VARCHAR(100) NOT NULL DEFAULT '',
    `max_rows` INTEGER NOT NULL DEFAULT 200,
    `is_data_consent` INTEGER NOT NULL DEFAULT 0,
    `updated_at` VARCHAR(19) NOT NULL
)
