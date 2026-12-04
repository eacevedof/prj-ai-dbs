package modules.aichat.domain.services;

import java.net.URI;
import java.net.URISyntaxException;

import modules.aichat.domain.enums.AiChatConfigEnum;

/**
 * La URL base de la API: sin espacios ni "/" final, solo http:// o https://, y con un host que el cliente HTTP pueda
 * usar. Es la comprobacion de la entrada del formulario: una URL mal formada es un 400, no un fallo tecnico al
 * conectar. El unico catch es el de URISyntaxException, que aqui significa "no vale".
 */
public final class NormalizeBaseUrlService {

    private NormalizeBaseUrlService() {
    }

    public static NormalizeBaseUrlService getInstance() {
        return new NormalizeBaseUrlService();
    }

    public String getNormalizedBaseUrl(String baseUrl) {
        String trimmedBaseUrl = baseUrl == null ? "" : baseUrl.trim();
        while (trimmedBaseUrl.endsWith(AiChatConfigEnum.URL_PATH_SEPARATOR)) {
            trimmedBaseUrl = trimmedBaseUrl.substring(0, trimmedBaseUrl.length() - 1);
        }
        return trimmedBaseUrl;
    }

    /**
     * Con http:// la API key viaja sin cifrar (la URL se compara tal cual la escribe el usuario).
     */
    public boolean isInsecure(String baseUrl) {
        return getNormalizedBaseUrl(baseUrl).toLowerCase().startsWith(AiChatConfigEnum.SCHEME_HTTP);
    }

    /**
     * El host al que se envian los datos (api.openai.com, localhost...); si la URL no vale, la propia URL.
     */
    public String getHost(String baseUrl) {
        String normalizedBaseUrl = getNormalizedBaseUrl(baseUrl);
        return isValid(normalizedBaseUrl) ? URI.create(normalizedBaseUrl).getHost() : normalizedBaseUrl;
    }

    public boolean isValid(String normalizedBaseUrl) {
        if (!normalizedBaseUrl.startsWith(AiChatConfigEnum.SCHEME_HTTP) && !normalizedBaseUrl.startsWith(AiChatConfigEnum.SCHEME_HTTPS)) {
            return false;
        }
        try {
            return new URI(normalizedBaseUrl).getHost() != null;
        }
        catch (URISyntaxException e) {
            return false;
        }
    }
}
