package modules.aichat.domain.enums;

/**
 * Las columnas de app_ai_config tal como las devuelve la BD local.
 */
public final class AiConfigColumnEnum {

    public static final String PROVIDER = "provider";
    public static final String BASE_URL = "base_url";
    public static final String API_KEY = "api_key";
    public static final String MODEL = "model";
    public static final String MAX_ROWS = "max_rows";
    public static final String IS_DATA_CONSENT = "is_data_consent";
    public static final String IS_WRITE_WITHOUT_SESSION_GUARD = "is_write_without_session_guard";

    private AiConfigColumnEnum() {
    }
}
