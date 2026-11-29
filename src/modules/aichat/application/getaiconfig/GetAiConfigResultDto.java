package modules.aichat.application.getaiconfig;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;
import static modules.shared.domain.Primitives.getUntrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class GetAiConfigResultDto {

    private final String provider;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final int maxRows;
    private final boolean isDataConsent;
    private final boolean isConfigured;

    private GetAiConfigResultDto(Map<String, Object> primitives) {
        this.provider = getTrimmedString(primitives.get(AiChatKeyEnum.PROVIDER));
        this.baseUrl = getTrimmedString(primitives.get(AiChatKeyEnum.BASE_URL));
        this.apiKey = getUntrimmedString(primitives.get(AiChatKeyEnum.API_KEY));
        this.model = getTrimmedString(primitives.get(AiChatKeyEnum.MODEL));
        this.maxRows = getInt(primitives.get(AiChatKeyEnum.MAX_ROWS));
        this.isDataConsent = getBool(primitives.get(AiChatKeyEnum.IS_DATA_CONSENT));
        this.isConfigured = getBool(primitives.get(AiChatKeyEnum.IS_CONFIGURED));
    }

    public static GetAiConfigResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetAiConfigResultDto(primitives);
    }

    public String getProvider() {
        return provider;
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

    public boolean isDataConsent() {
        return isDataConsent;
    }

    public boolean isConfigured() {
        return isConfigured;
    }
}
