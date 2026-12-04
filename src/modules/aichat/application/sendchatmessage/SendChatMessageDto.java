package modules.aichat.application.sendchatmessage;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getStringList;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.aichat.domain.enums.AiChatKeyEnum;

public final class SendChatMessageDto {

    private final String chatId;
    private final List<Map<String, Object>> messages;
    private final String userText;
    private final List<String> allowedConnectionUuids;
    private final List<String> writeConnectionUuids;

    private SendChatMessageDto(Map<String, Object> primitives) {
        this.chatId = getTrimmedString(primitives.get(AiChatKeyEnum.CHAT_ID));
        this.messages = getMessages(primitives.get(AiChatKeyEnum.MESSAGES));
        this.userText = getTrimmedString(primitives.get(AiChatKeyEnum.USER_TEXT));
        this.allowedConnectionUuids = getStringList(primitives.get(AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS));
        this.writeConnectionUuids = getStringList(primitives.get(AiChatKeyEnum.WRITE_CONNECTION_UUIDS));
    }

    public static SendChatMessageDto fromPrimitives(Map<String, Object> primitives) {
        return new SendChatMessageDto(primitives);
    }

    public String getChatId() {
        return chatId;
    }

    /**
     * La conversacion hasta ahora en formato OpenAI, sin el mensaje de sistema.
     */
    public List<Map<String, Object>> getMessages() {
        return messages;
    }

    public String getUserText() {
        return userText;
    }

    public List<String> getAllowedConnectionUuids() {
        return allowedConnectionUuids;
    }

    /**
     * Las conexiones con el check "Escritura IA" (sin la clave: ninguna, todo se pregunta).
     */
    public List<String> getWriteConnectionUuids() {
        return writeConnectionUuids;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> getMessages(Object messages) {
        return messages == null ? new ArrayList<>() : new ArrayList<>((List<Map<String, Object>>) messages);
    }
}
