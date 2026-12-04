package modules.aichat.infrastructure.repositories;

import modules.shared.infrastructure.repositories.AbstractSqliteRepository;

import core.boot.BootPathsEnum;

import modules.connections.infrastructure.components.SecretCipherComponent;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * app_ai_config: la fila unica de configuracion (escritura). La api key se cifra aqui, como las passwords de las
 * conexiones; vacia se guarda vacia.
 */
public final class AiConfigWriterSqliteRepository extends AbstractSqliteRepository {

    private AiConfigWriterSqliteRepository() {
    }

    public static AiConfigWriterSqliteRepository getInstance() {
        return new AiConfigWriterSqliteRepository();
    }

    public void upsertConfig(String baseUrl, String plainApiKey, String model, int maxRows, boolean isWriteWithoutSessionGuard, String updatedAt) {
        String sql = """
            -- upsertConfig
            INSERT INTO `app_ai_config` (id, provider, base_url, api_key, model, max_rows, is_write_without_session_guard, updated_at)
            VALUES (1, ?, ?, ?, ?, ?, ?, ?)
            ON CONFLICT(id) DO UPDATE SET
                base_url = excluded.base_url, api_key = excluded.api_key, model = excluded.model,
                max_rows = excluded.max_rows, is_write_without_session_guard = excluded.is_write_without_session_guard,
                updated_at = excluded.updated_at
            """;
        execute(sql, AiChatConfigEnum.PROVIDER_OPENAI, baseUrl, SecretCipherComponent.getInstance(BootPathsEnum.getPathAppHome()).encrypt(plainApiKey), model, maxRows,
            isWriteWithoutSessionGuard ? 1 : 0, updatedAt);
    }

    public void saveDataConsent(boolean isDataConsent, String updatedAt) {
        String sql = """
            -- saveDataConsent
            INSERT INTO `app_ai_config` (id, is_data_consent, updated_at)
            VALUES (1, ?, ?)
            ON CONFLICT(id) DO UPDATE SET is_data_consent = excluded.is_data_consent, updated_at = excluded.updated_at
            """;
        execute(sql, isDataConsent ? 1 : 0, updatedAt);
    }
}
