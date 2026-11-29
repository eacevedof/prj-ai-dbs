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
    public static final String IS_CONFIGURED = "isConfigured";
    public static final String MODEL_IDS = "modelIds";

    private AiChatKeyEnum() {
    }
}
