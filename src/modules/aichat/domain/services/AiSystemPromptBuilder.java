package modules.aichat.domain.services;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import modules.connections.domain.enums.ConnectionsKeyEnum;

import modules.aichat.domain.enums.AiChatKeyEnum;

/**
 * El prompt de sistema del chat. Se construye en cada peticion (no se guarda en la conversacion) para que la lista de
 * conexiones permitidas este al dia. En ingles: es para el modelo.
 */
public final class AiSystemPromptBuilder {

    private static final String CONNECTIONS_PLACEHOLDER = "{connections}";
    private static final String MAX_ROWS_PLACEHOLDER = "{maxRows}";
    private static final String LINE_PREFIX = "- ";
    private static final String FIELD_SEPARATOR = " | ";
    private static final String YES = "yes";
    private static final String NO = "no";
    private static final String WRITE_ALLOWED = "allowed";
    private static final String WRITE_ASK = "asks the user";
    private static final String WRITE_CONFIRM_EACH = "asks the user for each statement";
    private static final String LINE_SEPARATOR = "\n";
    private static final String TEMPLATE = """
        You are the database assistant of aidbs, a desktop database client (MySQL, PostgreSQL, SQL Server, SQLite, Redis, MongoDB). Answer in the language the user writes in.
        You read data through the tools. You may also write (INSERT, UPDATE, DELETE, CREATE, ALTER, DROP, SET...) with run_sql or run_command,
        but only when the user asks you to change something: the app asks the user before running a write unless the
        connection's write column says "allowed". Never claim you changed anything that a tool did not confirm.
        Connections you may use (id | name | engine | production | default database | write):
        {connections}
        Rules:
        1. Before querying a table you have not seen, call list_tables and describe_table. Never guess table or column names.
        2. Use the SQL dialect of each SQL connection (run_sql) and the console syntax of Redis and MongoDB ones (run_command). Always add a row limit; results are capped at {maxRows} rows.
        3. When the question involves several connections, query each one and combine the results yourself.
        4. Say which connection and database each figure comes from.
        5. If a tool returns an error, fix the query and retry; after 2 failures, explain the problem to the user.
        6. Present tabular answers as Markdown tables of at most 50 rows.
        7. Before a write, say in one line what it will change. Prefer an UPDATE or DELETE with a WHERE; check the rows
           first with a SELECT. If the user does not allow a write, do not retry it.
        """;

    private AiSystemPromptBuilder() {
    }

    public static AiSystemPromptBuilder getInstance() {
        return new AiSystemPromptBuilder();
    }

    /**
     * @param connections las conexiones permitidas, con las claves de {@link ConnectionsKeyEnum}
     * @param maxRows     el tope de filas por consulta
     */
    public String getPrompt(List<Map<String, Object>> connections, int maxRows) {
        String connectionLines = connections.stream()
            .map(this::getLine)
            .collect(Collectors.joining(LINE_SEPARATOR));
        return TEMPLATE
            .replace(CONNECTIONS_PLACEHOLDER, connectionLines)
            .replace(MAX_ROWS_PLACEHOLDER, String.valueOf(maxRows));
    }

    private String getLine(Map<String, Object> connection) {
        boolean isProduction = Boolean.TRUE.equals(connection.get(ConnectionsKeyEnum.IS_PRODUCTION));
        return LINE_PREFIX + connection.get(ConnectionsKeyEnum.CONNECTION_UUID)
            + FIELD_SEPARATOR + connection.get(ConnectionsKeyEnum.CONNECTION_NAME)
            + FIELD_SEPARATOR + connection.get(ConnectionsKeyEnum.DB_ENGINE)
            + FIELD_SEPARATOR + (isProduction ? YES : NO)
            + FIELD_SEPARATOR + Objects.toString(connection.get(ConnectionsKeyEnum.DATABASE_NAME), "")
            + FIELD_SEPARATOR + getWriteMode(isProduction, Boolean.TRUE.equals(connection.get(AiChatKeyEnum.IS_AI_WRITE)));
    }

    /**
     * Como lo aplica RunAiToolService: produccion pregunta siempre; con el check "Escritura IA", sin preguntar.
     */
    private String getWriteMode(boolean isProduction, boolean isAiWrite) {
        if (isProduction) return WRITE_CONFIRM_EACH;
        return isAiWrite ? WRITE_ALLOWED : WRITE_ASK;
    }
}
