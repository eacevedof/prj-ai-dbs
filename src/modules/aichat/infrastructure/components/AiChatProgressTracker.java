package modules.aichat.infrastructure.components;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * El progreso, el "Parar" y la sesion SQL en curso de cada conversacion, por id de chat. La ventana registra su listener
 * antes de enviar y lo quita al cerrar; sin listener (tests) no informa de nada. Mismo patron que
 * DbCopyProgressTracker. Cancelar no corta la peticion HTTP en vuelo: el servicio mira {@link #isCancelled} tras cada
 * llamada y descarta lo que llegue tarde.
 * <p>
 * Excepcion documentada (2026-12-03, repaso DDD 20): como DbCopyProgressTracker, este componente es el puente entre el
 * hilo del servicio y la ventana, asi que, aparte de ser estado compartido por chat, cumple dos cosas que un componente
 * suele no hacer: usa AiChatConfigEnum (las tres respuestas del permiso de escritura, que son del contrato entre ventana
 * y servicio) y {@link #requestWriteApproval} captura el TimeoutException del sondeo (es el ritmo de la espera, no un
 * error) y traduce Parar, la interrupcion del hilo o un futuro cancelado a "no". Se deja aqui y no en un servicio porque
 * moverlo obligaria a pasar el futuro (no es un primitivo) por el DTO del caso de uso. Ningun error se pierde: todos
 * acaban en WRITE_DENIED, la opcion segura.
 */
public final class AiChatProgressTracker {

    private static final Map<String, AiChatProgressListener> LISTENERS_BY_CHAT_ID = new ConcurrentHashMap<>();
    private static final Set<String> CANCELLED_CHAT_IDS = ConcurrentHashMap.newKeySet();
    private static final Map<String, String> RUNNING_SESSION_KEY_BY_CHAT_ID = new ConcurrentHashMap<>();
    private static final Map<String, Set<String>> WRITE_GRANTS_BY_CHAT_ID = new ConcurrentHashMap<>();

    private AiChatProgressTracker() {
    }

    public static AiChatProgressTracker getInstance() {
        return new AiChatProgressTracker();
    }

    public void register(String chatId, AiChatProgressListener aiChatProgressListener) {
        LISTENERS_BY_CHAT_ID.put(chatId, aiChatProgressListener);
    }

    public void unregister(String chatId) {
        LISTENERS_BY_CHAT_ID.remove(chatId);
        clearCancelled(chatId);
        clearRunningSessionKey(chatId);
    }

    public void notifyThinking(String chatId) {
        getListener(chatId).onThinking();
    }

    public void notifyToolStarted(String chatId, String toolName, String summary) {
        getListener(chatId).onToolStarted(toolName, summary);
    }

    public void notifyToolFinished(String chatId, boolean isError) {
        getListener(chatId).onToolFinished(isError);
    }

    /**
     * Pide parar: el servicio no sigue con la siguiente ronda ni con la siguiente herramienta.
     */
    public void cancel(String chatId) {
        CANCELLED_CHAT_IDS.add(chatId);
    }

    public boolean isCancelled(String chatId) {
        return CANCELLED_CHAT_IDS.contains(chatId);
    }

    /**
     * Quita la peticion de parar al acabar la conversacion, para que el siguiente envio empiece limpio.
     */
    public void clearCancelled(String chatId) {
        CANCELLED_CHAT_IDS.remove(chatId);
    }

    /**
     * La clave de la sesion SQL que la herramienta tiene en marcha (para cancelar su sentencia).
     */
    public void setRunningSessionKey(String chatId, String sessionKey) {
        RUNNING_SESSION_KEY_BY_CHAT_ID.put(chatId, sessionKey);
    }

    /**
     * La herramienta ya no tiene ninguna sentencia en marcha.
     */
    public void clearRunningSessionKey(String chatId) {
        RUNNING_SESSION_KEY_BY_CHAT_ID.remove(chatId);
    }

    /**
     * null si no hay ninguna sentencia en marcha.
     */
    public String getRunningSessionKey(String chatId) {
        return RUNNING_SESSION_KEY_BY_CHAT_ID.get(chatId);
    }

    /**
     * Pide permiso de escritura a la ventana y espera su respuesta. Parar (o cerrar la ventana) cuenta como "no" y
     * cancela el futuro, asi la ventana cierra su dialogo.
     * @return AiChatConfigEnum.WRITE_ONCE, WRITE_CONVERSATION o WRITE_DENIED
     */
    public String requestWriteApproval(String chatId, Map<String, Object> writeRequest) {
        CompletableFuture<String> approval = getListener(chatId).onWriteRequested(writeRequest);
        while (true) {
            if (isCancelled(chatId)) {
                approval.cancel(false);
                return AiChatConfigEnum.WRITE_DENIED;
            }
            try {
                return approval.get(AiChatConfigEnum.WRITE_APPROVAL_POLL_MS, TimeUnit.MILLISECONDS);
            }
            catch (TimeoutException e) {
                // sigue esperando: el usuario aun no ha contestado
            }
            catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                approval.cancel(false);
                return AiChatConfigEnum.WRITE_DENIED;
            }
            catch (ExecutionException | CancellationException e) {
                return AiChatConfigEnum.WRITE_DENIED;
            }
        }
    }

    /**
     * "Permitir en esta BD el resto de la conversacion": vale hasta "Nueva conversacion" o cerrar la ventana.
     */
    public void addWriteGrant(String chatId, String connectionUuid, String databaseName) {
        WRITE_GRANTS_BY_CHAT_ID.computeIfAbsent(chatId, key -> ConcurrentHashMap.newKeySet()).add(getWriteGrant(connectionUuid, databaseName));
    }

    public boolean hasWriteGrant(String chatId, String connectionUuid, String databaseName) {
        Set<String> writeGrants = WRITE_GRANTS_BY_CHAT_ID.get(chatId);
        return writeGrants != null && writeGrants.contains(getWriteGrant(connectionUuid, databaseName));
    }

    public void clearWriteGrants(String chatId) {
        WRITE_GRANTS_BY_CHAT_ID.remove(chatId);
    }

    private String getWriteGrant(String connectionUuid, String databaseName) {
        return connectionUuid + AiChatConfigEnum.WRITE_GRANT_SEPARATOR + databaseName;
    }

    private AiChatProgressListener getListener(String chatId) {
        return LISTENERS_BY_CHAT_ID.getOrDefault(chatId, AiChatProgressListener.NONE);
    }
}
