package modules.aichat.domain.services;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import modules.connections.domain.enums.DbEngineEnum;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiToolDescriptionEnum;
import modules.aichat.domain.enums.AiToolEnum;

/**
 * Las herramientas que se le ofrecen al modelo, en el formato "tools" de Chat Completions (mapas y listas que el
 * repositorio pasa a JSON). Las descripciones estan en {@link AiToolDescriptionEnum}.
 * <p>
 * list_connections va siempre. Las herramientas SQL solo si alguna de las conexiones permitidas es SQL, y run_command solo si alguna es Redis o MongoDB.
 */
public final class AiToolsSchemaBuilder {

    private static final Map<String, String> DESCRIPTIONS_BY_PARAM = Map.of(
        AiChatKeyEnum.CONNECTION_ID, AiToolDescriptionEnum.PARAM_CONNECTION_ID,
        AiChatKeyEnum.DATABASE, AiToolDescriptionEnum.PARAM_DATABASE,
        AiChatKeyEnum.TABLE, AiToolDescriptionEnum.PARAM_TABLE,
        AiChatKeyEnum.SQL, AiToolDescriptionEnum.PARAM_SQL,
        AiChatKeyEnum.COMMAND, AiToolDescriptionEnum.PARAM_COMMAND
    );

    private AiToolsSchemaBuilder() {
    }

    public static AiToolsSchemaBuilder getInstance() {
        return new AiToolsSchemaBuilder();
    }

    /**
     * @param engines los motores de las conexiones permitidas
     * @return la lista "tools" lista para la peticion
     */
    public List<Map<String, Object>> getTools(List<String> engines) {
        List<Map<String, Object>> tools = new ArrayList<>();
        tools.add(getTool(AiToolEnum.LIST_CONNECTIONS, AiToolDescriptionEnum.LIST_CONNECTIONS, List.of()));
        if (engines.stream().anyMatch(dbEngine -> DbEngineEnum.REDIS.equals(dbEngine) || DbEngineEnum.MONGODB.equals(dbEngine))) {
            tools.add(getTool(
                AiToolEnum.RUN_COMMAND, AiToolDescriptionEnum.RUN_COMMAND,
                List.of(AiChatKeyEnum.CONNECTION_ID, AiChatKeyEnum.DATABASE, AiChatKeyEnum.COMMAND)
            ));
        }
        if (engines.stream().noneMatch(DbEngineEnum::isSql)) {
            return tools;
        }
        tools.add(getTool(AiToolEnum.LIST_DATABASES, AiToolDescriptionEnum.LIST_DATABASES, List.of(AiChatKeyEnum.CONNECTION_ID)));
        tools.add(getTool(
            AiToolEnum.LIST_TABLES, AiToolDescriptionEnum.LIST_TABLES, List.of(AiChatKeyEnum.CONNECTION_ID, AiChatKeyEnum.DATABASE)
        ));
        tools.add(getTool(
            AiToolEnum.DESCRIBE_TABLE, AiToolDescriptionEnum.DESCRIBE_TABLE,
            List.of(AiChatKeyEnum.CONNECTION_ID, AiChatKeyEnum.DATABASE, AiChatKeyEnum.TABLE)
        ));
        tools.add(getTool(
            AiToolEnum.RUN_SQL, AiToolDescriptionEnum.RUN_SQL,
            List.of(AiChatKeyEnum.CONNECTION_ID, AiChatKeyEnum.DATABASE, AiChatKeyEnum.SQL)
        ));
        return tools;
    }

    /**
     * Todos los parametros son de texto y obligatorios.
     */
    private Map<String, Object> getTool(String toolName, String toolDescription, List<String> paramNames) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (String paramName : paramNames) {
            properties.put(paramName, Primitives.of(
                AiChatKeyEnum.TYPE, AiChatConfigEnum.TYPE_STRING,
                AiChatKeyEnum.DESCRIPTION, DESCRIPTIONS_BY_PARAM.get(paramName)
            ));
        }
        return Primitives.of(
            AiChatKeyEnum.TYPE, AiChatConfigEnum.TYPE_FUNCTION,
            AiChatKeyEnum.FUNCTION, Primitives.of(
                AiChatKeyEnum.NAME, toolName,
                AiChatKeyEnum.DESCRIPTION, toolDescription,
                AiChatKeyEnum.PARAMETERS, Primitives.of(
                    AiChatKeyEnum.TYPE, AiChatConfigEnum.TYPE_OBJECT,
                    AiChatKeyEnum.PROPERTIES, properties,
                    AiChatKeyEnum.REQUIRED, paramNames
                )
            )
        );
    }
}
