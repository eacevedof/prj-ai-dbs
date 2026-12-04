package modules.aichat.infrastructure.components;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * Lo que el chat cuenta mientras piensa y ejecuta herramientas (la ventana lo pinta en la barra de pasos).
 */
public interface AiChatProgressListener {

    AiChatProgressListener NONE = new AiChatProgressListener() {
    };

    /**
     * El modelo esta respondiendo (una peticion a la API en vuelo).
     */
    default void onThinking() {
    }

    /**
     * Empieza una herramienta: su nombre y un resumen de lo que pide.
     */
    default void onToolStarted(String toolName, String summary) {
    }

    /**
     * Termina la herramienta en curso.
     */
    default void onToolFinished(boolean isError) {
    }

    /**
     * La IA quiere escribir y hace falta el permiso del usuario. Se llama desde el hilo del servicio y no bloquea: la
     * ventana pregunta y completa el futuro con AiChatConfigEnum.WRITE_ONCE, WRITE_CONVERSATION o WRITE_DENIED. Sin
     * ventana (tests, chat cerrado) la respuesta es no.
     * @param writeRequest AiChatKeyEnum CONNECTION_NAME, DATABASE_NAME, SQL_QUERY e IS_PRODUCTION
     */
    default CompletableFuture<String> onWriteRequested(Map<String, Object> writeRequest) {
        return CompletableFuture.completedFuture(AiChatConfigEnum.WRITE_DENIED);
    }
}
