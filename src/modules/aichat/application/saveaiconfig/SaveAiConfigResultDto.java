package modules.aichat.application.saveaiconfig;

import java.util.Map;

public final class SaveAiConfigResultDto {

    private SaveAiConfigResultDto(Map<String, Object> primitives) {
    }

    public static SaveAiConfigResultDto fromPrimitives(Map<String, Object> primitives) {
        return new SaveAiConfigResultDto(primitives);
    }
}
