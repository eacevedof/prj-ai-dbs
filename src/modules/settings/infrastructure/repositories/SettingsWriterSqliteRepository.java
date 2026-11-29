package modules.settings.infrastructure.repositories;

import modules.shared.infrastructure.repositories.AbstractSqliteRepository;

/**
 * app_settings: una fila por preferencia (escritura).
 */
public final class SettingsWriterSqliteRepository extends AbstractSqliteRepository {

    private SettingsWriterSqliteRepository() {
    }

    public static SettingsWriterSqliteRepository getInstance() {
        return new SettingsWriterSqliteRepository();
    }

    public void upsertSetting(String settingKey, String settingValue, String updatedAt) {
        String sql = """
            -- upsertSetting
            INSERT INTO `app_settings` (setting_key, setting_value, updated_at)
            VALUES (?, ?, ?)
            ON CONFLICT(setting_key) DO UPDATE SET setting_value = excluded.setting_value, updated_at = excluded.updated_at
            """;
        execute(sql, settingKey, settingValue, updatedAt);
    }
}
