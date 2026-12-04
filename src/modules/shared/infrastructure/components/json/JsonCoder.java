package modules.shared.infrastructure.components.json;

import java.util.Map;

import org.bson.Document;
import org.bson.json.JsonMode;
import org.bson.json.JsonWriterSettings;

/**
 * JSON de ida y vuelta con mapas y listas de Java. Envuelve la libreria (org.bson): el resto de la app habla con este
 * componente y no con ella. No captura: un texto que no es un objeto JSON lanza la excepcion de la libreria tal cual.
 */
public final class JsonCoder {

    // sin RELAXED un Long sale como {"$numberLong":...}, que no es JSON corriente (OpenAI lo rechaza)
    private static final JsonWriterSettings JSON_WRITER_SETTINGS = JsonWriterSettings.builder().outputMode(JsonMode.RELAXED).build();

    private static final String OBJECT_START = "{";

    private JsonCoder() {
    }

    public static JsonCoder getInstance() {
        return new JsonCoder();
    }

    /**
     * Si el texto es un objeto JSON a simple vista (empieza por llave): un texto que no lo es se puede rechazar sin capturar.
     */
    public boolean isObject(String json) {
        return json != null && json.stripLeading().startsWith(OBJECT_START);
    }

    /**
     * El objeto JSON como mapa: los objetos anidados son Map<String, Object> y los arrays, List.
     * @throws RuntimeException la de la libreria si el texto no es un objeto JSON
     */
    public Map<String, Object> getDecodedObject(String json) {
        return Document.parse(json);
    }

    /**
     * El mapa (con mapas y listas dentro) como texto JSON.
     */
    public String getEncodedObject(Map<String, Object> jsonObject) {
        return new Document(jsonObject).toJson(JSON_WRITER_SETTINGS);
    }
}
