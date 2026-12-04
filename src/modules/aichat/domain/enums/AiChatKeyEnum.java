package modules.aichat.domain.enums;

/**
 * Claves de los Map que cruzan capas (servicio, dto, repositorio). Ninguna clave suelta en servicios ni controllers.
 */
public final class AiChatKeyEnum {

    public static final String PROVIDER = "provider";
    public static final String BASE_URL = "baseUrl";
    public static final String API_KEY = "apiKey";
    public static final String MODEL = "model";
    public static final String MAX_ROWS = "maxRows";
    public static final String IS_DATA_CONSENT = "isDataConsent";
    public static final String IS_WRITE_WITHOUT_SESSION_GUARD = "isWriteWithoutSessionGuard";
    public static final String IS_CONFIGURED = "isConfigured";
    public static final String MODEL_IDS = "modelIds";

    // la respuesta de GET /models y el cuerpo de error de la API
    public static final String DATA = "data";
    public static final String ERROR = "error";

    // la conversacion y su resultado (casos de uso de la fase 2)
    public static final String CHAT_ID = "chatId";
    public static final String MESSAGES = "messages";
    public static final String USER_TEXT = "userText";
    public static final String ALLOWED_CONNECTION_UUIDS = "allowedConnectionUuids";
    // las conexiones con el check "Escritura IA": la IA escribe en ellas sin preguntar (salvo produccion)
    public static final String WRITE_CONNECTION_UUIDS = "writeConnectionUuids";
    public static final String IS_AI_WRITE = "isAiWrite";
    public static final String IS_SELECTED = "isSelected";
    public static final String DB_ENGINE = "dbEngine";
    public static final String IS_PRODUCTION = "isProduction";
    public static final String ANSWER = "answer";
    public static final String TOOL_STEPS = "toolSteps";
    public static final String PROMPT_TOKENS = "promptTokens";
    public static final String COMPLETION_TOKENS = "completionTokens";
    public static final String IS_CANCELLED = "isCancelled";
    public static final String TOOL_NAME = "toolName";
    public static final String ARGUMENTS_JSON = "argumentsJson";
    public static final String CONNECTION_NAME = "connectionName";
    public static final String SUMMARY = "summary";
    public static final String IS_ERROR = "isError";
    public static final String CONTENT = "content";

    // entrada de los servicios de otros modulos (connections, explorer, query)
    public static final String CONNECTION_UUID = "connectionUuid";
    public static final String SESSION_KEY = "sessionKey";
    public static final String SESSION_KEY_PREFIX = "sessionKeyPrefix";
    public static final String DATABASE_NAME = "databaseName";
    public static final String TABLE_NAME = "tableName";
    public static final String SQL_QUERY = "sqlQuery";
    public static final String IS_CONFIRMED = "isConfirmed";

    // argumentos que escribe el modelo en cada herramienta (JSON de function calling)
    public static final String CONNECTION_ID = "connection_id";
    public static final String DATABASE = "database";
    public static final String TABLE = "table";
    public static final String SQL = "sql";
    public static final String COMMAND = "command";
    public static final String COMMAND_LINE = "commandLine";

    // el contrato con OpenAI (Chat Completions): nombres del JSON
    public static final String ROLE = "role";
    public static final String ID = "id";
    public static final String TOOL_CALL_ID = "tool_call_id";
    public static final String TOOL_CALLS = "tool_calls";
    public static final String TYPE = "type";
    public static final String FUNCTION = "function";
    public static final String NAME = "name";
    public static final String ARGUMENTS = "arguments";
    public static final String TOOLS = "tools";
    public static final String TOOL_CHOICE = "tool_choice";
    public static final String CHOICES = "choices";
    public static final String MESSAGE = "message";
    public static final String USAGE = "usage";
    public static final String USAGE_PROMPT_TOKENS = "prompt_tokens";
    public static final String USAGE_COMPLETION_TOKENS = "completion_tokens";

    // el esquema JSON de las herramientas (function calling)
    public static final String DESCRIPTION = "description";
    public static final String PARAMETERS = "parameters";
    public static final String PROPERTIES = "properties";
    public static final String REQUIRED = "required";

    private AiChatKeyEnum() {
    }
}
