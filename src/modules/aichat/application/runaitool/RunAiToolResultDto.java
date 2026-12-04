package modules.aichat.application.runaitool;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class RunAiToolResultDto {

    private final String content;
    private final String connectionName;
    private final String summary;
    private final boolean isError;

    private RunAiToolResultDto(Map<String, Object> primitives) {
        this.content = getTrimmedString(primitives.get(AiChatKeyEnum.CONTENT));
        this.connectionName = getTrimmedString(primitives.get(AiChatKeyEnum.CONNECTION_NAME));
        this.summary = getTrimmedString(primitives.get(AiChatKeyEnum.SUMMARY));
        this.isError = getBool(primitives.get(AiChatKeyEnum.IS_ERROR));
    }

    public static RunAiToolResultDto fromPrimitives(Map<String, Object> primitives) {
        return new RunAiToolResultDto(primitives);
    }

    /**
     * Lo que vuelve al modelo como contenido del mensaje "tool".
     */
    public String getContent() {
        return content;
    }

    public String getConnectionName() {
        return connectionName;
    }

    /**
     * Lo que ve el usuario en la barra de pasos: la SQL en run_sql; "BD de X", "tablas de X"... en el resto.
     */
    public String getSummary() {
        return summary;
    }

    public boolean isError() {
        return isError;
    }
}
