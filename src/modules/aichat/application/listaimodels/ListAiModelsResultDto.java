package modules.aichat.application.listaimodels;

import java.util.List;
import java.util.Map;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class ListAiModelsResultDto {

    private final List<String> modelIds;

    private ListAiModelsResultDto(Map<String, Object> primitives) {
        this.modelIds = List.copyOf(castModelIds(primitives.get(AiChatKeyEnum.MODEL_IDS)));
    }

    public static ListAiModelsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ListAiModelsResultDto(primitives);
    }

    @SuppressWarnings("unchecked")
    private static List<String> castModelIds(Object value) {
        return value instanceof List<?> list ? (List<String>) list : List.of();
    }

    public List<String> getModelIds() {
        return modelIds;
    }
}
