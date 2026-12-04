package modules.aichat.application.cancelaistatement;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class CancelAiChatStatementDto {

    private final String sessionKey;

    private CancelAiChatStatementDto(Map<String, Object> primitives) {
        this.sessionKey = getTrimmedString(primitives.get(AiChatKeyEnum.SESSION_KEY));
    }

    public static CancelAiChatStatementDto fromPrimitives(Map<String, Object> primitives) {
        return new CancelAiChatStatementDto(primitives);
    }

    /**
     * La sesion SQL en la que corre la sentencia que hay que parar.
     */
    public String getSessionKey() {
        return sessionKey;
    }
}
