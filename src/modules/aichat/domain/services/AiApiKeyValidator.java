package modules.aichat.domain.services;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * Dice si una API key se puede mandar en la cabecera Authorization. Una key con un salto de linea interior, otro caracter
 * de control o fuera de Latin-1 pasa el trim pero el cliente HTTP la rechaza con un error que lleva la key entera; por
 * eso se comprueba antes, sin guardarla ni mandarla.
 */
public final class AiApiKeyValidator {

    private AiApiKeyValidator() {
    }

    public static AiApiKeyValidator getInstance() {
        return new AiApiKeyValidator();
    }

    /**
     * @param apiKey la key ya recortada; vacia es valida (es "sin configurar")
     */
    public boolean isValid(String apiKey) {
        return apiKey.chars().noneMatch(character -> Character.isISOControl(character) || character > AiChatConfigEnum.MAX_HEADER_CHAR);
    }
}
