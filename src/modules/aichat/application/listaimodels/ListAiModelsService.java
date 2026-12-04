package modules.aichat.application.listaimodels;

import java.io.IOException;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiApiKeyValidator;
import modules.aichat.domain.services.NormalizeBaseUrlService;
import modules.aichat.infrastructure.repositories.OpenAiReaderHttpRepository;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Pide a la API la lista de modelos con la URL y la key del formulario (aun sin guardar).
 */
public final class ListAiModelsService {

    private final NormalizeBaseUrlService normalizeBaseUrlService;
    private final AiApiKeyValidator aiApiKeyValidator;
    private final OpenAiReaderHttpRepository openAiReaderHttpRepository;
    private ListAiModelsDto listAiModelsDto;

    private ListAiModelsService() {
        this.aiApiKeyValidator = AiApiKeyValidator.getInstance();
        this.normalizeBaseUrlService = NormalizeBaseUrlService.getInstance();
        this.openAiReaderHttpRepository = OpenAiReaderHttpRepository.getInstance();
    }

    public static ListAiModelsService getInstance() {
        return new ListAiModelsService();
    }

    /**
     * @throws AiChatException si falta la key, la URL no vale, o la API responde con error
     */
    public ListAiModelsResultDto invoke(ListAiModelsDto listAiModelsDto) throws IOException, InterruptedException {
        this.listAiModelsDto = listAiModelsDto;
        failIfWrongInput();

        String baseUrl = normalizeBaseUrlService.getNormalizedBaseUrl(listAiModelsDto.getBaseUrl());
        List<String> modelIds = openAiReaderHttpRepository.getModelIds(baseUrl, listAiModelsDto.getApiKey());
        return ListAiModelsResultDto.fromPrimitives(Primitives.of(AiChatKeyEnum.MODEL_IDS, modelIds));
    }

    /**
     * @throws AiChatException
     */
    private void failIfWrongInput() {
        if (listAiModelsDto.getApiKey().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.MISSING_API_KEY));
        }
        if (!aiApiKeyValidator.isValid(listAiModelsDto.getApiKey())) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_API_KEY_CHARS));
        }
        if (!normalizeBaseUrlService.isValid(normalizeBaseUrlService.getNormalizedBaseUrl(listAiModelsDto.getBaseUrl()))) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_BASE_URL));
        }
    }
}
