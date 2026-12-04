package modules.aichat.domain.exceptions;

import modules.shared.domain.exceptions.InterfaceException;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * Error del chat con IA. El codigo es el del HTTP de OpenAI cuando lo hay (401, 404, 429...), 400 si la entrada no vale
 * y 503 si no hay red. Nunca lleva la API key en el mensaje.
 */
public final class AiChatException extends RuntimeException implements InterfaceException {

    private final int code;

    private AiChatException(String message, int code) {
        super(message);
        this.code = code;
    }

    public static AiChatException badRequestCustom(String message) {
        return new AiChatException(message, AiChatConfigEnum.CODE_BAD_REQUEST);
    }

    public static AiChatException withCode(int code, String message) {
        return new AiChatException(message, code);
    }

    @Override
    public int getCode() {
        return code;
    }
}
