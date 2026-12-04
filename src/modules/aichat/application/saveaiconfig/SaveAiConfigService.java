package modules.aichat.application.saveaiconfig;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiApiKeyValidator;
import modules.aichat.domain.services.NormalizeBaseUrlService;
import modules.aichat.infrastructure.repositories.AiConfigWriterSqliteRepository;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Guarda la configuracion de la IA. La key puede ir vacia (= sin configurar); la URL se guarda sin "/" final.
 */
public final class SaveAiConfigService {

    private final NormalizeBaseUrlService normalizeBaseUrlService;
    private final AiApiKeyValidator aiApiKeyValidator;
    private final AiConfigWriterSqliteRepository aiConfigWriterSqliteRepository;
    private final DateTimer dateTimer;
    private SaveAiConfigDto saveAiConfigDto;

    private SaveAiConfigService() {
        this.aiApiKeyValidator = AiApiKeyValidator.getInstance();
        this.normalizeBaseUrlService = NormalizeBaseUrlService.getInstance();
        this.aiConfigWriterSqliteRepository = AiConfigWriterSqliteRepository.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static SaveAiConfigService getInstance() {
        return new SaveAiConfigService();
    }

    /**
     * @throws AiChatException si la URL, las filas o el modelo no valen
     */
    public SaveAiConfigResultDto invoke(SaveAiConfigDto saveAiConfigDto) {
        this.saveAiConfigDto = saveAiConfigDto;
        failIfWrongInput();

        aiConfigWriterSqliteRepository.upsertConfig(
            normalizeBaseUrlService.getNormalizedBaseUrl(saveAiConfigDto.getBaseUrl()),
            saveAiConfigDto.getApiKey(),
            saveAiConfigDto.getModel(),
            saveAiConfigDto.getMaxRows(),
            saveAiConfigDto.isWriteWithoutSessionGuard(),
            dateTimer.getNowDt()
        );
        return SaveAiConfigResultDto.fromPrimitives(Primitives.of());
    }

    /**
     * @throws AiChatException
     */
    private void failIfWrongInput() {
        if (!aiApiKeyValidator.isValid(saveAiConfigDto.getApiKey())) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_API_KEY_CHARS));
        }
        if (!normalizeBaseUrlService.isValid(normalizeBaseUrlService.getNormalizedBaseUrl(saveAiConfigDto.getBaseUrl()))) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_BASE_URL));
        }
        if (saveAiConfigDto.getMaxRows() < AiChatConfigEnum.MAX_ROWS_MIN || saveAiConfigDto.getMaxRows() > AiChatConfigEnum.MAX_ROWS_MAX) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_MAX_ROWS_X_X, AiChatConfigEnum.MAX_ROWS_MIN, AiChatConfigEnum.MAX_ROWS_MAX));
        }
        if (saveAiConfigDto.getModel().length() > AiChatConfigEnum.MAX_MODEL_CHARS) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.MODEL_TOO_LONG_X, AiChatConfigEnum.MAX_MODEL_CHARS));
        }
    }
}
