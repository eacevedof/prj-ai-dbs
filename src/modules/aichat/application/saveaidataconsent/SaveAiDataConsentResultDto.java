package modules.aichat.application.saveaidataconsent;

import java.util.Map;

public final class SaveAiDataConsentResultDto {

    private SaveAiDataConsentResultDto(Map<String, Object> primitives) {
    }

    public static SaveAiDataConsentResultDto fromPrimitives(Map<String, Object> primitives) {
        return new SaveAiDataConsentResultDto(primitives);
    }
}
