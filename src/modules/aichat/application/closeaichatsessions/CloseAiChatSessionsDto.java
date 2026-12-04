package modules.aichat.application.closeaichatsessions;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class CloseAiChatSessionsDto {

    private final String sessionKeyPrefix;

    private CloseAiChatSessionsDto(Map<String, Object> primitives) {
        this.sessionKeyPrefix = getTrimmedString(primitives.get(AiChatKeyEnum.SESSION_KEY_PREFIX));
    }

    public static CloseAiChatSessionsDto fromPrimitives(Map<String, Object> primitives) {
        return new CloseAiChatSessionsDto(primitives);
    }

    /**
     * El id de la conversacion: cuelgan de el las sesiones de cada conexion ("<chatId>:<conexion>").
     */
    public String getSessionKeyPrefix() {
        return sessionKeyPrefix;
    }
}
