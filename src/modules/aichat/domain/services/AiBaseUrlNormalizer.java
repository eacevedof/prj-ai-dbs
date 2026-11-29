package modules.aichat.domain.services;

/**
 * La URL base de la API: sin espacios ni "/" final, y solo http:// o https://.
 */
public final class AiBaseUrlNormalizer {

    private AiBaseUrlNormalizer() {
    }

    public static String normalize(String baseUrl) {
        String trimmed = baseUrl == null ? "" : baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    public static boolean isValid(String normalizedBaseUrl) {
        return normalizedBaseUrl.startsWith("http://") || normalizedBaseUrl.startsWith("https://");
    }
}
