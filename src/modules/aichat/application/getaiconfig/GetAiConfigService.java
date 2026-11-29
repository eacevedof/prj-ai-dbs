package modules.aichat.application.getaiconfig;

import java.util.Map;

import modules.shared.domain.Primitives;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.infrastructure.repositories.AiConfigReaderSqliteRepository;

/**
 * La configuracion de la IA. Sin fila guardada, los valores por defecto (sin key ni modelo: no configurada).
 */
public final class GetAiConfigService {

    private final AiConfigReaderSqliteRepository aiConfigReaderSqliteRepository;

    private GetAiConfigService() {
        this.aiConfigReaderSqliteRepository = AiConfigReaderSqliteRepository.getInstance();
    }

    public static GetAiConfigService getInstance() {
        return new GetAiConfigService();
    }

    /**
     * La key va descifrada: la usa el dialogo para rellenar el campo.
     */
    public GetAiConfigResultDto invoke(GetAiConfigDto getAiConfigDto) {
        Map<String, Object> config = aiConfigReaderSqliteRepository.getConfig();
        if (config == null) {
            config = Primitives.of(
                AiChatKeyEnum.PROVIDER, AiChatConfigEnum.PROVIDER_OPENAI,
                AiChatKeyEnum.BASE_URL, AiChatConfigEnum.DEFAULT_BASE_URL,
                AiChatKeyEnum.API_KEY, "",
                AiChatKeyEnum.MODEL, "",
                AiChatKeyEnum.MAX_ROWS, AiChatConfigEnum.MAX_ROWS_DEFAULT,
                AiChatKeyEnum.IS_DATA_CONSENT, false
            );
        }
        boolean isConfigured = !Primitives.getTrimmedString(config.get(AiChatKeyEnum.API_KEY)).isEmpty()
            && !Primitives.getTrimmedString(config.get(AiChatKeyEnum.MODEL)).isEmpty();
        Map<String, Object> result = Primitives.merge(config, Primitives.of(AiChatKeyEnum.IS_CONFIGURED, isConfigured));
        return GetAiConfigResultDto.fromPrimitives(result);
    }
}
