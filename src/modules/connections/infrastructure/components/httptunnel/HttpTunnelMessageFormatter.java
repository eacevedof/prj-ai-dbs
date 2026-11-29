package modules.connections.infrastructure.components.httptunnel;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Los mensajes del tunel (HttpTunnelMessageEnum) con sus argumentos: "tunnel: HTTP {0}" + 502 = "tunnel: HTTP 502".
 * Sin traduccion: son errores del adaptador de protocolo, en ingles (no estan en los .po). Asi el componente no depende
 * del traductor de la app.
 */
public final class HttpTunnelMessageFormatter {

    private static final Pattern PLACEHOLDER_PATTERN = Pattern.compile("\\{(\\d+)}");

    private HttpTunnelMessageFormatter() {
    }

    public static HttpTunnelMessageFormatter getInstance() {
        return new HttpTunnelMessageFormatter();
    }

    /**
     * Cada {n} por el argumento n; un {n} sin argumento se deja tal cual.
     */
    public String getMessage(String message, Object... args) {
        Matcher placeholderMatcher = PLACEHOLDER_PATTERN.matcher(message);
        StringBuilder formatted = new StringBuilder();
        while (placeholderMatcher.find()) {
            int argIndex = Integer.parseInt(placeholderMatcher.group(1));
            String replacement = argIndex < args.length ? String.valueOf(args[argIndex]) : placeholderMatcher.group();
            placeholderMatcher.appendReplacement(formatted, Matcher.quoteReplacement(replacement));
        }
        placeholderMatcher.appendTail(formatted);
        return formatted.toString();
    }
}
