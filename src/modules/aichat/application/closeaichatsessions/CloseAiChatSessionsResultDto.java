package modules.aichat.application.closeaichatsessions;

import java.util.Map;

public final class CloseAiChatSessionsResultDto {

    private CloseAiChatSessionsResultDto(Map<String, Object> primitives) {
    }

    public static CloseAiChatSessionsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new CloseAiChatSessionsResultDto(primitives);
    }
}
