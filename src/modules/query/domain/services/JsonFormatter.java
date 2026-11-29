package modules.query.domain.services;

/**
 * JSON de una celda formateado (feature 43), sin librerias: un analizador descendente que valida y re-escribe con
 * sangria de 2 espacios. Solo objetos y arrays cuentan como JSON (un numero o una cadena sueltos se ven tal cual).
 * Las cadenas se copian sin tocar (escapes incluidos). Cada paso comprueba lo que viene antes de leerlo y devuelve
 * false si el JSON no es valido: no se lanza nada.
 */
public final class JsonFormatter {

    private static final String INDENT = "  ";
    private static final char END_OF_JSON = '\0';

    private String json;
    private int position;
    private StringBuilder output;

    private JsonFormatter() {
    }

    public static JsonFormatter getInstance() {
        return new JsonFormatter();
    }

    public boolean isJson(String value) {
        return getPrettyJson(value) != null;
    }

    /**
     * El JSON formateado, o null si el valor no es un objeto/array JSON valido.
     */
    public String getPrettyJson(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty() || (trimmed.charAt(0) != '{' && trimmed.charAt(0) != '[')) return null;

        json = trimmed;
        position = 0;
        output = new StringBuilder();
        if (!isValueWritten(0)) return null;
        skipWhitespace();
        return position == json.length() ? output.toString() : null;
    }

    private boolean isValueWritten(int depth) {
        skipWhitespace();
        return switch (getCurrent()) {
            case END_OF_JSON -> false;
            case '{' -> isContainerWritten(depth, '}', true);
            case '[' -> isContainerWritten(depth, ']', false);
            case '"' -> isStringWritten();
            default -> isLiteralWritten();
        };
    }

    private boolean isContainerWritten(int depth, char closing, boolean isObject) {
        output.append(json.charAt(position));
        position++;
        skipWhitespace();
        if (getCurrent() == closing) {
            output.append(closing);
            position++;
            return true;
        }
        while (true) {
            output.append('\n').append(INDENT.repeat(depth + 1));
            if (isObject) {
                skipWhitespace();
                if (getCurrent() != '"' || !isStringWritten()) return false;
                skipWhitespace();
                if (getCurrent() != ':') return false;
                position++;
                output.append(": ");
            }
            if (!isValueWritten(depth + 1)) return false;
            skipWhitespace();
            char separator = getCurrent();
            if (separator == ',') {
                output.append(',');
                position++;
                continue;
            }
            if (separator != closing) return false;
            position++;
            output.append('\n').append(INDENT.repeat(depth)).append(closing);
            return true;
        }
    }

    private boolean isStringWritten() {
        int start = position;
        position++;
        while (position < json.length() && json.charAt(position) != '"') {
            position += json.charAt(position) == '\\' ? 2 : 1;
        }
        if (position >= json.length()) return false;
        position++;
        output.append(json, start, position);
        return true;
    }

    /**
     * Numeros, true, false y null.
     */
    private boolean isLiteralWritten() {
        int start = position;
        while (position < json.length() && ",}] \t\r\n".indexOf(json.charAt(position)) == -1) {
            position++;
        }
        String literal = json.substring(start, position);
        if (!literal.equals("true") && !literal.equals("false") && !literal.equals("null")
            && !literal.matches("-?(?:0|[1-9]\\d*)(?:\\.\\d+)?(?:[eE][+-]?\\d+)?")) {
            return false;
        }
        output.append(literal);
        return true;
    }

    private char getCurrent() {
        return position < json.length() ? json.charAt(position) : END_OF_JSON;
    }

    private void skipWhitespace() {
        while (position < json.length() && Character.isWhitespace(json.charAt(position))) {
            position++;
        }
    }
}
