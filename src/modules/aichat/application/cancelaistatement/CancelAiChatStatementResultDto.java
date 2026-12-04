package modules.aichat.application.cancelaistatement;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class CancelAiChatStatementResultDto {

    private final boolean isCancelled;

    private CancelAiChatStatementResultDto(Map<String, Object> primitives) {
        this.isCancelled = getBool(primitives.get(AiChatKeyEnum.IS_CANCELLED));
    }

    public static CancelAiChatStatementResultDto fromPrimitives(Map<String, Object> primitives) {
        return new CancelAiChatStatementResultDto(primitives);
    }

    /**
     * true si habia una sentencia en marcha y se le pidio al servidor que la corte.
     */
    public boolean isCancelled() {
        return isCancelled;
    }
}
