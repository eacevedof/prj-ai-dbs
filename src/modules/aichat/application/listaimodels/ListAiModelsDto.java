package modules.aichat.application.listaimodels;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

/**
 * Los datos del formulario, aun sin guardar.
 */
public final class ListAiModelsDto {

    private final String baseUrl;
    private final String apiKey;

    private ListAiModelsDto(Map<String, Object> primitives) {
        this.baseUrl = getTrimmedString(primitives.get(AiChatKeyEnum.BASE_URL));
        this.apiKey = getUntrimmedString(primitives.get(AiChatKeyEnum.API_KEY)).trim();
    }

    public static ListAiModelsDto fromPrimitives(Map<String, Object> primitives) {
        return new ListAiModelsDto(primitives);
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }
}
