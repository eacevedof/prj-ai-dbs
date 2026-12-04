package modules.aichat.application.listaimodels;

import java.util.List;
import java.util.Map;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class ListAiModelsResultDto {

    private final List<String> modelIds;

    private ListAiModelsResultDto(Map<String, Object> primitives) {
        this.modelIds = primitives.get(AiChatKeyEnum.MODEL_IDS) instanceof List<?> modelIdsPrimitive
            ? modelIdsPrimitive.stream().map(String::valueOf).toList()
            : List.of();
    }

    public static ListAiModelsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ListAiModelsResultDto(primitives);
    }

    public List<String> getModelIds() {
        return modelIds;
    }
}
