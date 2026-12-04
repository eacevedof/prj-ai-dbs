package modules.aichat.domain.enums;

/**
 * Las cifras y los textos fijos de la ventana del chat (no son texto de interfaz: no pasan por los .po). Las clases CSS
 * van en SharedStyleEnum.
 */
public final class AiChatUiEnum {

    public static final String PATH_WINDOW = "/modules/aichat/infrastructure/views/ai-chat-window.fxml";
    public static final String PATH_CONFIG_DIALOG = "/modules/aichat/infrastructure/views/ai-config-dialog.fxml";

    // filas del cuadro de texto de un mensaje: se ajusta al contenido entre estos limites
    public static final int MAX_TEXT_ROWS = 30;
    public static final int MIN_TEXT_ROWS = 1;
    // separacion entre los pasos en vivo y entre los controles de una fila
    public static final int LIVE_STEPS_SPACING = 4;
    public static final int ROW_SPACING = 6;
    public static final double SCROLL_END = 1.0;

    public static final String STEP_SEPARATOR = " · ";
    public static final String LINE_SEPARATOR = "\n";
    public static final String COUNT_FORMAT = "%,d";

    // nombres de los hilos en segundo plano (salen en errors.log)
    public static final String THREAD_SEND = "ai-chat-send";
    public static final String THREAD_STOP = "ai-chat-stop";
    public static final String THREAD_CLOSE = "ai-chat-close";
    public static final String THREAD_LIST_MODELS = "ai-list-models";

    private AiChatUiEnum() {
    }
}
