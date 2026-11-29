package modules.files.infrastructure.components;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.bson.BSONException;
import org.bson.BsonArray;
import org.bson.BsonBoolean;
import org.bson.BsonDocument;
import org.bson.BsonDouble;
import org.bson.BsonInt64;
import org.bson.BsonNull;
import org.bson.BsonString;
import org.bson.BsonValue;
import org.bson.json.JsonMode;
import org.bson.json.JsonParseException;
import org.bson.json.JsonWriterSettings;

/**
 * JSON &lt;-&gt; objetos, envolviendo el lector y escritor JSON de BSON (ya viene con el driver de MongoDB). Un fichero es
 * una lista de objetos: un array (.json) o un objeto por linea (JSON Lines). Cada objeto sale como un Map ordenado de
 * clave a Long, Double, Boolean, String o null (null explicito); los objetos y listas anidados, como su texto JSON y con
 * su clave en nestedJsonKeys. Las columnas y sus tipos los decide JsonTableBuilder (dominio). Un error de sintaxis sale
 * como JsonLineParseException, con la linea del objeto que falla.
 */
public final class JsonTableConverter {

    private static final String ARRAY_START = "[";
    private static final String INDENT = "    ";

    private JsonTableConverter() {
    }

    public static JsonTableConverter getInstance() {
        return new JsonTableConverter();
    }

    /**
     * null si el JSON no es una lista de objetos.
     * @param untrimmedBody el texto sin BOM (las lineas en blanco del principio cuentan para el numero de linea)
     * @param isEmptyArray si un fichero vacio es un array (.json) y no JSON Lines
     * @throws JsonLineParseException si no es JSON valido (con la linea)
     */
    public JsonDocuments getDocuments(String untrimmedBody, boolean isEmptyArray) {
        String body = untrimmedBody.trim();
        // las lineas en blanco del principio cuentan: el numero de linea de un error es el del fichero
        int firstLineNumber = getLineNumber(untrimmedBody, untrimmedBody.indexOf(body), 1);
        boolean isArray = body.startsWith(ARRAY_START) || (body.isEmpty() && isEmptyArray);
        List<BsonDocument> bsonDocuments = isArray ? getArrayDocuments(body, firstLineNumber) : getLineDocuments(body, firstLineNumber);
        if (bsonDocuments == null) return null;

        List<Map<String, Object>> documents = new ArrayList<>();
        List<Set<String>> nestedJsonKeys = new ArrayList<>();
        for (BsonDocument bsonDocument : bsonDocuments) {
            Map<String, Object> document = new LinkedHashMap<>();
            Set<String> documentNestedKeys = new HashSet<>();
            for (Map.Entry<String, BsonValue> entry : bsonDocument.entrySet()) {
                BsonValue value = entry.getValue();
                if (value.isDocument() || value.isArray()) documentNestedKeys.add(entry.getKey());
                document.put(entry.getKey(), getValue(value));
            }
            documents.add(document);
            nestedJsonKeys.add(documentNestedKeys);
        }
        return new JsonDocuments(isArray, documents, nestedJsonKeys);
    }

    /**
     * Los objetos de vuelta a JSON, sin BOM: el array con un objeto por bloque indentado; JSON Lines, uno por linea.
     * @param documents de clave a Long, Double, Boolean, String o null
     * @param jsonKeys las claves cuyo texto vuelve a ser un objeto o una lista si es JSON valido (si no, texto)
     */
    public String getText(boolean isArray, List<Map<String, Object>> documents, Set<String> jsonKeys, String lineSeparator) {
        JsonWriterSettings jsonWriterSettings = JsonWriterSettings.builder()
            .outputMode(JsonMode.RELAXED)
            .indent(isArray)
            .indentCharacters(INDENT)
            .newLineCharacters(lineSeparator)
            .build();
        List<String> documentTexts = new ArrayList<>();
        for (Map<String, Object> document : documents) {
            BsonDocument bsonDocument = new BsonDocument();
            for (Map.Entry<String, Object> entry : document.entrySet()) {
                bsonDocument.put(entry.getKey(), getBsonValue(entry.getValue(), jsonKeys.contains(entry.getKey())));
            }
            documentTexts.add(bsonDocument.toJson(jsonWriterSettings));
        }
        StringBuilder text = new StringBuilder();
        if (!isArray) {
            for (String documentText : documentTexts) text.append(documentText).append(lineSeparator);
            return text.toString();
        }
        if (documentTexts.isEmpty()) return text.append("[]").append(lineSeparator).toString();
        text.append("[").append(lineSeparator);
        for (int i = 0; i < documentTexts.size(); i++) {
            text.append(INDENT).append(documentTexts.get(i).replace(lineSeparator, lineSeparator + INDENT));
            text.append(i < documentTexts.size() - 1 ? "," : "").append(lineSeparator);
        }
        return text.append("]").append(lineSeparator).toString();
    }

    private List<BsonDocument> getArrayDocuments(String body, int firstLineNumber) {
        if (body.isEmpty()) return List.of();
        BsonArray bsonArray;
        try {
            bsonArray = BsonArray.parse(body);
        }
        catch (JsonParseException | BSONException e) {
            throw getLocatedException(body, firstLineNumber, e);
        }
        List<BsonDocument> documents = new ArrayList<>();
        for (BsonValue bsonValue : bsonArray) {
            if (!bsonValue.isDocument()) return null;
            documents.add(bsonValue.asDocument());
        }
        return documents;
    }

    private List<BsonDocument> getLineDocuments(String body, int firstLineNumber) {
        List<BsonDocument> documents = new ArrayList<>();
        String[] lines = body.split("\\R", -1);
        for (int lineIndex = 0; lineIndex < lines.length; lineIndex++) {
            String trimmedLine = lines[lineIndex].trim();
            if (trimmedLine.isEmpty()) continue;
            if (!trimmedLine.startsWith("{")) return null;
            try {
                documents.add(BsonDocument.parse(trimmedLine));
            }
            catch (JsonParseException | BSONException e) {
                throw new JsonLineParseException(firstLineNumber + lineIndex, e.getMessage(), e);
            }
        }
        return documents;
    }

    /**
     * El lector de BSON no dice donde falla: se recorren los elementos de primer nivel del array (respetando cadenas y
     * anidados) y se lee cada uno por separado; el primero que no se lee da la linea. Si todos se leen (array sin
     * cerrar, basura al final), la ultima linea.
     */
    private JsonLineParseException getLocatedException(String body, int firstLineNumber, RuntimeException parseException) {
        int depth = 0;
        int elementStart = -1;
        boolean isInString = false;
        boolean isEscaped = false;
        for (int charIndex = 1; charIndex < body.length(); charIndex++) {
            char character = body.charAt(charIndex);
            if (isInString) {
                if (isEscaped) isEscaped = false;
                else if (character == '\\') isEscaped = true;
                else if (character == '"') isInString = false;
                continue;
            }
            if (elementStart == -1 && !Character.isWhitespace(character) && character != ',' && character != ']') elementStart = charIndex;
            if (character == '"') isInString = true;
            else if (character == '{' || character == '[') depth++;
            else if (character == '}' || character == ']') depth--;
            boolean isElementEnd = elementStart != -1 && ((depth == 0 && character == ',') || depth < 0);
            if (!isElementEnd) continue;
            String elementText = body.substring(elementStart, charIndex);
            try {
                BsonArray.parse("[" + elementText + "]");
            }
            catch (JsonParseException | BSONException elementException) {
                return new JsonLineParseException(getLineNumber(body, elementStart, firstLineNumber), elementException.getMessage(), elementException);
            }
            if (depth < 0) break;
            elementStart = -1;
        }
        int failedAt = elementStart == -1 ? body.length() - 1 : elementStart;
        return new JsonLineParseException(getLineNumber(body, failedAt, firstLineNumber), parseException.getMessage(), parseException);
    }

    private int getLineNumber(String text, int charIndex, int firstLineNumber) {
        int lineNumber = firstLineNumber;
        for (int index = 0; index < charIndex && index < text.length(); index++) {
            if (text.charAt(index) == '\n') lineNumber++;
        }
        return lineNumber;
    }

    /**
     * Un valor leido, a Java: enteros a Long, reales (y Decimal128) a Double, booleanos, textos; los anidados, su texto
     * JSON; cualquier otro tipo de BSON (fechas, ObjectId...), su texto.
     */
    private Object getValue(BsonValue value) {
        if (value.isNull()) return null;
        if (value.isInt32()) return (long) value.asInt32().getValue();
        if (value.isInt64()) return value.asInt64().getValue();
        if (value.isDouble()) return value.asDouble().getValue();
        if (value.isDecimal128()) return value.asDecimal128().getValue().bigDecimalValue().doubleValue();
        if (value.isBoolean()) return value.asBoolean().getValue();
        if (value.isString()) return value.asString().getValue();
        if (value.isDocument()) return value.asDocument().toJson(JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build());
        if (value.isArray()) return getArrayJson(value.asArray());
        return value.toString();
    }

    private String getArrayJson(BsonArray bsonArray) {
        String wrapped = new BsonDocument("a", bsonArray).toJson(JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build());
        return wrapped.substring(wrapped.indexOf('['), wrapped.lastIndexOf(']') + 1);
    }

    private BsonValue getBsonValue(Object value, boolean isJsonKey) {
        if (value == null) return BsonNull.VALUE;
        if (isJsonKey) return getJsonOrString(String.valueOf(value));
        if (value instanceof Long longValue) return new BsonInt64(longValue);
        if (value instanceof Double doubleValue) return new BsonDouble(doubleValue);
        if (value instanceof Boolean bool) return BsonBoolean.valueOf(bool);
        return new BsonString(String.valueOf(value));
    }

    private BsonValue getJsonOrString(String text) {
        String trimmedText = text.trim();
        try {
            if (trimmedText.startsWith("{")) return BsonDocument.parse(trimmedText);
            if (trimmedText.startsWith("[")) return BsonArray.parse(trimmedText);
        }
        catch (JsonParseException e) {
            // lo que el usuario escribio no es JSON: se guarda como texto, sin perderlo
        }
        return new BsonString(text);
    }

    /**
     * Lo que da getDocuments: si era un array, los objetos y, por objeto, sus claves anidadas.
     */
    public record JsonDocuments(boolean isArray, List<Map<String, Object>> documents, List<Set<String>> nestedJsonKeys) {
    }
}
