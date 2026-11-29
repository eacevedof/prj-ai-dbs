package modules.aichat.application.listaimodels;

import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiBaseUrlNormalizer;
import modules.aichat.infrastructure.repositories.OpenAiHttpRepository;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Pide a la API la lista de modelos con la URL y la key del formulario (aun sin guardar).
 */
public final class ListAiModelsService {

    private final OpenAiHttpRepository openAiHttpRepository;
    private ListAiModelsDto listAiModelsDto;

    private ListAiModelsService() {
        this.openAiHttpRepository = OpenAiHttpRepository.getInstance();
    }

    public static ListAiModelsService getInstance() {
        return new ListAiModelsService();
    }

    /**
     * @throws AiChatException si falta la key, la URL no vale, o la API responde con error
     */
    public ListAiModelsResultDto invoke(ListAiModelsDto listAiModelsDto) {
        this.listAiModelsDto = listAiModelsDto;
        failIfWrongInput();

        String baseUrl = AiBaseUrlNormalizer.normalize(listAiModelsDto.getBaseUrl());
        List<String> modelIds = openAiHttpRepository.getModelIds(baseUrl, listAiModelsDto.getApiKey());
        return ListAiModelsResultDto.fromPrimitives(Primitives.of(AiChatKeyEnum.MODEL_IDS, modelIds));
    }

    /**
     * @throws AiChatException
     */
    private void failIfWrongInput() {
        if (listAiModelsDto.getApiKey().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.MISSING_API_KEY));
        }
        if (!AiBaseUrlNormalizer.isValid(AiBaseUrlNormalizer.normalize(listAiModelsDto.getBaseUrl()))) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_BASE_URL));
        }
    }
}
