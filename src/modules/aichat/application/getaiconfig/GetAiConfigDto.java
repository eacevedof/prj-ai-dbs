package modules.aichat.application.getaiconfig;

import java.util.Map;

public final class GetAiConfigDto {

    private GetAiConfigDto(Map<String, Object> primitives) {
    }

    public static GetAiConfigDto fromPrimitives(Map<String, Object> primitives) {
        return new GetAiConfigDto(primitives);
    }
}
