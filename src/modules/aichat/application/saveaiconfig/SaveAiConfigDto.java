package modules.aichat.application.saveaiconfig;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class SaveAiConfigDto {

    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int maxRows;

    private SaveAiConfigDto(Map<String, Object> primitives) {
        this.baseUrl = getTrimmedString(primitives.get(AiChatKeyEnum.BASE_URL));
        this.apiKey = getUntrimmedString(primitives.get(AiChatKeyEnum.API_KEY)).trim();
        this.model = getTrimmedString(primitives.get(AiChatKeyEnum.MODEL));
        this.maxRows = getInt(primitives.get(AiChatKeyEnum.MAX_ROWS));
    }

    public static SaveAiConfigDto fromPrimitives(Map<String, Object> primitives) {
        return new SaveAiConfigDto(primitives);
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getApiKey() {
        return apiKey;
    }

    public String getModel() {
        return model;
    }

    public int getMaxRows() {
        return maxRows;
    }
}
