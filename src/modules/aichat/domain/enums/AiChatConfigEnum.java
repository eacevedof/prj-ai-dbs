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

    // vueltas modelo -> herramienta por pregunta
    public static final int MAX_TOOL_ROUNDS = 10;
    // lo que se le devuelve al modelo por herramienta, y lo que se corta una celda
    public static final int MAX_TOOL_RESULT_CHARS = 20000;
    public static final int MAX_CELL_CHARS = 500;

    public static final int CONNECT_TIMEOUT_SECONDS = 15;
    public static final int REQUEST_TIMEOUT_SECONDS = 180;

    public static final int MAX_MODEL_CHARS = 100;

    // prefijo de las sesiones del chat (fase 2)
    public static final String SESSION_PREFIX = "aichat-";

    private AiChatConfigEnum() {
    }
}
