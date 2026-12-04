package modules.aichat.domain.services;

import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;

/**
 * Lo que la ventana del chat muestra ANTES de ejecutar una herramienta: la SQL en run_sql, "BD de la conexion" en
 * list_databases... Sale de los argumentos que pidio el modelo (ya leidos del JSON por RunAiToolService), sin tocar la
 * BD. De una herramienta que no conoce, su nombre.
 */
public final class AiToolSummaryBuilder {

    private AiToolSummaryBuilder() {
    }

    public static AiToolSummaryBuilder getInstance() {
        return new AiToolSummaryBuilder();
    }

    /**
     * @param toolArguments los argumentos de la herramienta, con las claves de {@link AiChatKeyEnum}
     */
    public String getSummary(String toolName, Map<String, Object> toolArguments) {
        return switch (toolName) {
            case AiToolEnum.RUN_SQL -> getArgument(toolArguments, AiChatKeyEnum.SQL);
            case AiToolEnum.RUN_COMMAND -> getArgument(toolArguments, AiChatKeyEnum.COMMAND);
            case AiToolEnum.LIST_DATABASES -> __(AiChatMessageEnum.SUMMARY_DATABASES_OF_CONNECTION);
            case AiToolEnum.LIST_TABLES -> __(AiChatMessageEnum.SUMMARY_TABLES_OF_X, getArgument(toolArguments, AiChatKeyEnum.DATABASE));
            case AiToolEnum.DESCRIBE_TABLE -> __(AiChatMessageEnum.SUMMARY_COLUMNS_OF_X,
                getArgument(toolArguments, AiChatKeyEnum.DATABASE) + AiChatConfigEnum.QUALIFIED_NAME_SEPARATOR + getArgument(toolArguments, AiChatKeyEnum.TABLE));
            case AiToolEnum.LIST_CONNECTIONS -> __(AiChatMessageEnum.SUMMARY_CONNECTIONS);
            default -> toolName;
        };
    }

    private String getArgument(Map<String, Object> toolArguments, String argumentName) {
        return Primitives.getUntrimmedString(toolArguments.get(argumentName));
    }
}
