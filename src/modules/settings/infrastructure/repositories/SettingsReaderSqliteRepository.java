package modules.settings.infrastructure.repositories;

import java.util.List;
import java.util.Map;

import modules.shared.infrastructure.repositories.AbstractSqliteRepository;
import static modules.shared.domain.Primitives.getTrimmedString;

/**
 * app_settings: una fila por preferencia (lectura).
 */
public final class SettingsReaderSqliteRepository extends AbstractSqliteRepository {

    private SettingsReaderSqliteRepository() {
    }

    public static SettingsReaderSqliteRepository getInstance() {
        return new SettingsReaderSqliteRepository();
    }

    /**
     * null si no se ha guardado nunca.
     */
    public String getSettingValue(String settingKey) {
        String sql = """
            -- getSettingValue
            SELECT setting_value
            FROM `app_settings`
            WHERE 1=1
            AND setting_key = ?
            """;
        List<Map<String, Object>> rows = query(sql, settingKey);
        return rows.isEmpty() ? null : getTrimmedString(rows.getFirst().get("setting_value"));
    }
}
