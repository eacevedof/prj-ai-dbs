package modules.aichat.domain.enums;

/**
 * Todas las cifras del chat con IA en un solo sitio (feature 54). Las fases 2 y 3 añaden aqui sus limites.
 */
public final class AiChatConfigEnum {

    public static final String PROVIDER_OPENAI = "openai";
    public static final String DEFAULT_BASE_URL = "https://api.openai.com/v1";

    // filas por consulta de la IA
    public static final int MAX_ROWS_DEFAULT = 200;
    public static final int MAX_ROWS_MIN = 1;
    public static final int MAX_ROWS_MAX = 1000;

    // el texto de una orden de Redis o MongoDB que vuelve al modelo
    public static final int MAX_COMMAND_OUTPUT_CHARS = 20000;

    // vueltas modelo -> herramienta por pregunta
    public static final int MAX_TOOL_ROUNDS = 10;
    // lo que se le devuelve al modelo por herramienta, y lo que se corta una celda
    public static final int MAX_TOOL_RESULT_CHARS = 20000;
    public static final int MAX_CELL_CHARS = 500;

    public static final int CONNECT_TIMEOUT_SECONDS = 15;
    public static final int REQUEST_TIMEOUT_SECONDS = 180;

    // la API de OpenAI: rutas, cabeceras y el codigo de una respuesta que no se puede leer
    public static final String MODELS_PATH = "/models";
    public static final String CHAT_COMPLETIONS_PATH = "/chat/completions";
    public static final String HEADER_AUTHORIZATION = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String HEADER_CONTENT_TYPE = "Content-Type";
    public static final String CONTENT_TYPE_JSON = "application/json";
    public static final int HTTP_OK = 200;
    public static final int HTTP_UNAUTHORIZED = 401;
    public static final int HTTP_NOT_FOUND = 404;
    public static final int HTTP_TOO_MANY_REQUESTS = 429;
    public static final int CODE_BAD_RESPONSE = 502;
    // el detalle de un error sin cuerpo legible: "HTTP 500"
    public static final String HTTP_STATUS_PREFIX = "HTTP ";

    public static final int MAX_MODEL_CHARS = 100;
    // un valor de cabecera HTTP solo admite Latin-1 y sin caracteres de control (si no, el cliente HTTP lo rechaza con el valor entero)
    public static final int MAX_HEADER_CHAR = 255;

    // la URL base de la API: esquemas admitidos y separador de ruta
    public static final String SCHEME_HTTP = "http://";
    public static final String SCHEME_HTTPS = "https://";
    public static final String URL_PATH_SEPARATOR = "/";

    // el codigo de una entrada que no vale
    public static final int CODE_BAD_REQUEST = 400;

    // expresiones regulares del clasificador de SQL
    public static final String REGEX_WORD_BOUNDARY = "\\b";
    public static final String REGEX_WHITESPACE = "\\s+";
    public static final String REGEX_PRAGMA_NAME_END = "[\\s(]";
    // el SQL: comillas de literal, comentarios y la barra de escape (con ella el guard no sabe leer igual que el motor)
    public static final String SQL_QUOTE = "'";
    public static final String SQL_LINE_COMMENT = "--";
    public static final String SQL_BLOCK_COMMENT = "/*";
    public static final String ESCAPE_CHAR = "\\";

    // Redis: indice de BD valido y SELECT con el que cada orden fija la BD de la sesion del chat
    public static final String REDIS_DATABASE_REGEX = "\\d{1,3}";
    public static final String REDIS_SELECT_PREFIX = "SELECT ";
    public static final String REDIS_DEFAULT_DATABASE = "0";

    // prefijo de las sesiones del chat (fase 2)
    public static final String SESSION_PREFIX = "aichat-";

    // valores del contrato con OpenAI (no son texto de interfaz)
    public static final String ROLE_SYSTEM = "system";
    public static final String ROLE_USER = "user";
    public static final String ROLE_ASSISTANT = "assistant";
    public static final String ROLE_TOOL = "tool";
    public static final String TYPE_FUNCTION = "function";
    public static final String TOOL_CHOICE_AUTO = "auto";
    public static final String TYPE_OBJECT = "object";
    public static final String TYPE_STRING = "string";

    // prefijo del texto que vuelve al modelo cuando una herramienta falla (el modelo lo ve como contenido)
    public static final String TOOL_ERROR_PREFIX = "ERROR: ";

    // la respuesta del usuario cuando la IA quiere escribir (dialogo de la ventana del chat)
    public static final String WRITE_ONCE = "once";
    public static final String WRITE_CONVERSATION = "conversation";
    public static final String WRITE_DENIED = "denied";
    // conexion y BD de un permiso de escritura "toda la conversacion"
    public static final String WRITE_GRANT_SEPARATOR = "|";
    // cada cuanto mira el servicio si se ha pulsado Parar mientras espera la respuesta del dialogo
    public static final int WRITE_APPROVAL_POLL_MS = 200;

    // base de datos y tabla en los resumenes de describe_table
    public static final String QUALIFIED_NAME_SEPARATOR = ".";

    private AiChatConfigEnum() {
    }
}
