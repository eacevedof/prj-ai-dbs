package modules.aichat.application.runaitool;

import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getStringList;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class RunAiToolDto {

    private final String chatId;
    private final String toolName;
    private final String argumentsJson;
    private final List<String> allowedConnectionUuids;
    private final List<String> writeConnectionUuids;
    private final int maxRows;
    private final boolean isWriteWithoutSessionGuard;

    private RunAiToolDto(Map<String, Object> primitives) {
        this.chatId = getTrimmedString(primitives.get(AiChatKeyEnum.CHAT_ID));
        this.toolName = getTrimmedString(primitives.get(AiChatKeyEnum.TOOL_NAME));
        this.argumentsJson = getTrimmedString(primitives.get(AiChatKeyEnum.ARGUMENTS_JSON));
        this.allowedConnectionUuids = getStringList(primitives.get(AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS));
        this.writeConnectionUuids = getStringList(primitives.get(AiChatKeyEnum.WRITE_CONNECTION_UUIDS));
        this.maxRows = getInt(primitives.get(AiChatKeyEnum.MAX_ROWS));
        this.isWriteWithoutSessionGuard = getBool(primitives.get(AiChatKeyEnum.IS_WRITE_WITHOUT_SESSION_GUARD));
    }

    public static RunAiToolDto fromPrimitives(Map<String, Object> primitives) {
        return new RunAiToolDto(primitives);
    }

    public String getChatId() {
        return chatId;
    }

    public String getToolName() {
        return toolName;
    }

    /**
     * El texto tal cual de OpenAI: un String con JSON dentro (gotcha 141), se parsea aqui.
     */
    public String getArgumentsJson() {
        return argumentsJson;
    }

    public List<String> getAllowedConnectionUuids() {
        return allowedConnectionUuids;
    }

    /**
     * Las conexiones con el check "Escritura IA": ahi la IA escribe sin preguntar (en produccion se pregunta igual).
     */
    public List<String> getWriteConnectionUuids() {
        return writeConnectionUuids;
    }

    public int getMaxRows() {
        return maxRows;
    }

    /**
     * La opcion de Configurar IA: sin ella, una escritura se rechaza donde la sesion no puede ir en solo lectura.
     */
    public boolean isWriteWithoutSessionGuard() {
        return isWriteWithoutSessionGuard;
    }
}
