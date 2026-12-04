package modules.aichat.application.saveaidataconsent;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class SaveAiDataConsentDto {

    private final boolean isDataConsent;

    private SaveAiDataConsentDto(Map<String, Object> primitives) {
        this.isDataConsent = getBool(primitives.get(AiChatKeyEnum.IS_DATA_CONSENT));
    }

    public static SaveAiDataConsentDto fromPrimitives(Map<String, Object> primitives) {
        return new SaveAiDataConsentDto(primitives);
    }

    public boolean isDataConsent() {
        return isDataConsent;
    }
}
