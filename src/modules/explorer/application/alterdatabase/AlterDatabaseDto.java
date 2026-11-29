package modules.explorer.application.alterdatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

/**
 * Guardar el "Alter Database": la BD como estaba al abrir el dialogo ("original") y como queda ("edited"), y si ya se
 * confirmo produccion.
 */
public final class AlterDatabaseDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final Map<String, Object> original;
    private final Map<String, Object> edited;
    private final boolean isConfirmed;

    private AlterDatabaseDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.original = getMap(primitives.get("original"));
        this.edited = getMap(primitives.get("edited"));
        this.isConfirmed = getBool(primitives.get("isConfirmed"));
    }

    public static AlterDatabaseDto fromPrimitives(Map<String, Object> primitives) {
        return new AlterDatabaseDto(primitives);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> getMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
    }

    public String getConnectionUuid() {
        return connectionUuid;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public Map<String, Object> getOriginal() {
        return original;
    }

    public Map<String, Object> getEdited() {
        return edited;
    }

    public boolean isConfirmed() {
        return isConfirmed;
    }
}
