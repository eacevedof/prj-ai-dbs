package modules.aichat.infrastructure.repositories;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.repositories.AbstractSqliteRepository;

import core.boot.BootPathsEnum;

import modules.connections.infrastructure.components.SecretCipherComponent;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiConfigColumnEnum;

/**
 * app_ai_config: la fila unica de configuracion (lectura). La api key sale descifrada; si no se puede descifrar
 * (otro usuario o otro PC) sale vacia, como las passwords de las conexiones.
 */
public final class AiConfigReaderSqliteRepository extends AbstractSqliteRepository {

    private AiConfigReaderSqliteRepository() {
    }

    public static AiConfigReaderSqliteRepository getInstance() {
        return new AiConfigReaderSqliteRepository();
    }

    /**
     * null si todavia no se ha guardado nada.
     */
    public Map<String, Object> getConfig() {
        String sql = """
            -- getConfig
            SELECT provider, base_url, api_key, model, max_rows, is_data_consent, is_write_without_session_guard
            FROM `app_ai_config`
            WHERE 1=1
            AND id = 1
            """;
        List<Map<String, Object>> rows = query(sql);
        if (rows.isEmpty()) return null;

        Map<String, Object> row = rows.getFirst();
        Map<String, Object> config = new LinkedHashMap<>();
        config.put(AiChatKeyEnum.PROVIDER, Primitives.getTrimmedString(row.get(AiConfigColumnEnum.PROVIDER)));
        config.put(AiChatKeyEnum.BASE_URL, Primitives.getTrimmedString(row.get(AiConfigColumnEnum.BASE_URL)));
        config.put(AiChatKeyEnum.API_KEY, getDecryptedApiKey(Primitives.getUntrimmedString(row.get(AiConfigColumnEnum.API_KEY))));
        config.put(AiChatKeyEnum.MODEL, Primitives.getTrimmedString(row.get(AiConfigColumnEnum.MODEL)));
        config.put(AiChatKeyEnum.MAX_ROWS, Primitives.getInt(row.get(AiConfigColumnEnum.MAX_ROWS)));
        config.put(AiChatKeyEnum.IS_DATA_CONSENT, Primitives.getBool(row.get(AiConfigColumnEnum.IS_DATA_CONSENT)));
        config.put(AiChatKeyEnum.IS_WRITE_WITHOUT_SESSION_GUARD, Primitives.getBool(row.get(AiConfigColumnEnum.IS_WRITE_WITHOUT_SESSION_GUARD)));
        return config;
    }

    private String getDecryptedApiKey(String storedApiKey) {
        SecretCipherComponent secretCipherComponent = SecretCipherComponent.getInstance(BootPathsEnum.getPathAppHome());
        try {
            return secretCipherComponent.decrypt(storedApiKey);
        }
        catch (IllegalStateException e) {
            return "";
        }
    }
}
