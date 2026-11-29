package modules.aichat.domain.enums;

/**
 * Mensajes de error del módulo (clave en ingles; la traduccion va en los .po de aichat).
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

    private AiChatMessageEnum() {
    }
}
