package modules.aichat.application.sendchatmessage;

import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class SendChatMessageResultDto {

    private final List<Map<String, Object>> messages;
    private final String answer;
    private final List<Map<String, Object>> toolSteps;
    private final int promptTokens;
    private final int completionTokens;
    private final boolean isCancelled;

    @SuppressWarnings("unchecked")
    private SendChatMessageResultDto(Map<String, Object> primitives) {
        this.messages = (List<Map<String, Object>>) primitives.get(AiChatKeyEnum.MESSAGES);
        this.answer = getTrimmedString(primitives.get(AiChatKeyEnum.ANSWER));
        this.toolSteps = (List<Map<String, Object>>) primitives.get(AiChatKeyEnum.TOOL_STEPS);
        this.promptTokens = getInt(primitives.get(AiChatKeyEnum.PROMPT_TOKENS));
        this.completionTokens = getInt(primitives.get(AiChatKeyEnum.COMPLETION_TOKENS));
        this.isCancelled = getBool(primitives.get(AiChatKeyEnum.IS_CANCELLED));
    }

    public static SendChatMessageResultDto fromPrimitives(Map<String, Object> primitives) {
        return new SendChatMessageResultDto(primitives);
    }

    /**
     * La conversacion entera, para la siguiente pregunta.
     */
    public List<Map<String, Object>> getMessages() {
        return messages;
    }

    public String getAnswer() {
        return answer;
    }

    /**
     * Cada herramienta: TOOL_NAME, CONNECTION_NAME, SUMMARY e IS_ERROR (lo que pinta la ventana).
     */
    public List<Map<String, Object>> getToolSteps() {
        return toolSteps;
    }

    public int getPromptTokens() {
        return promptTokens;
    }

    public int getCompletionTokens() {
        return completionTokens;
    }

    public boolean isCancelled() {
        return isCancelled;
    }
}
