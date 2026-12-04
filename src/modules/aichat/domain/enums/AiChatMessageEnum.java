package modules.aichat.domain.enums;

/**
 * Mensajes del módulo, casi todos de error, mas los SUMMARY_* (el resumen de cada herramienta que ve el usuario). Clave
 * en ingles; la traduccion va en los .po de aichat.
 */
public final class AiChatMessageEnum {

    public static final String MISSING_API_KEY = "Missing API key";
    public static final String INVALID_BASE_URL = "The base URL must start with http:// or https://";
    public static final String INVALID_MAX_ROWS_X_X = "Max rows must be between {0} and {1}";
    public static final String MODEL_TOO_LONG_X = "The model name is longer than {0} characters";
    public static final String API_KEY_NOT_VALID = "The API key is not valid";
    public static final String MODEL_NOT_FOUND_X = "The model {0} does not exist or you do not have access to it";
    public static final String QUOTA_EXCEEDED_X = "OpenAI rate limit or quota exceeded: {0}";
    public static final String API_ERROR_X_X = "API error ({0}): {1}";
    public static final String CANNOT_CONNECT_X_X = "Could not connect to {0}: {1}";
    // el detalle ({1}) de API_ERROR_X_X y CANNOT_CONNECT_X_X: va tal cual, sin traducir
    public static final String DETAIL_INVALID_JSON_RESPONSE = "invalid JSON response";
    public static final String DETAIL_INTERRUPTED = "interrupted";

    // run_sql: una sentencia por llamada; una escritura que el usuario no permite vuelve al modelo con este motivo
    public static final String EMPTY_SQL = "The SQL is empty";
    public static final String EMPTY_COMMAND = "The command is empty";
    public static final String TOOL_NEEDS_COMMAND_ENGINE_X = "{0} only works on Redis and MongoDB connections; use run_sql here";
    public static final String INVALID_REDIS_DATABASE_X = "invalid Redis database index: {0}";
    public static final String OUTPUT_TRUNCATED_X = "... (output cut at {0} characters)";
    public static final String ONLY_ONE_STATEMENT = "Only one statement per call";
    public static final String WRITE_DENIED_X = "the user did not allow this write on {0}; do not retry it unless the user asks you to";
    public static final String WRITE_NOT_GUARDED_X = "writes are blocked on {0}: the server cannot keep this session read-only; tell the user to enable them in Configure AI if they want you to write here";
    public static final String ROWS_AFFECTED_X = "OK: {0} rows affected";

    // conversacion (fase 2): validacion de la entrada y limite de pasos (la interfaz lo muestra)
    public static final String FIELD_IS_REQUIRED_X = "{0} is required";
    public static final String NO_CONNECTION_ALLOWED = "Choose at least one open connection";
    public static final String MISSING_MODEL = "The AI model is not configured";
    public static final String DATA_CONSENT_REQUIRED = "You must accept sending your data to the AI provider before chatting";
    public static final String INVALID_API_KEY_CHARS = "The API key contains line breaks or other characters that cannot be sent";
    public static final String MAX_STEPS_X = "The limit of {0} steps was reached without a final answer";
    public static final String INVALID_API_RESPONSE = "The API response has no choices";
    public static final String INVALID_TOOL_CALL = "The API returned a tool call without a function";

    // herramientas (fase 2): lo que vuelve al modelo como "ERROR: ..." y el resumen que ve el usuario
    public static final String CONNECTION_NOT_ALLOWED_X = "connection not allowed: {0}; call list_connections";
    public static final String TOOL_NEEDS_SQL_X = "{0} only works on SQL connections";
    public static final String UNKNOWN_TOOL_X = "unknown tool: {0}";
    public static final String INVALID_JSON_ARGUMENTS = "invalid JSON arguments";
    public static final String CANCELLED = "cancelled";
    public static final String NO_RESULT = "the statement returned no result";
    public static final String SUMMARY_CONNECTIONS = "connections";
    public static final String SUMMARY_DATABASES_OF_X = "databases of {0}";
    public static final String SUMMARY_TABLES_OF_X = "tables of {0}";
    public static final String SUMMARY_COLUMNS_OF_X = "columns of {0}";
    public static final String SUMMARY_DATABASES_OF_CONNECTION = "databases of the connection";

    private AiChatMessageEnum() {
    }
}
