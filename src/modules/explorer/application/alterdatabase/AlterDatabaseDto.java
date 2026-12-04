package modules.explorer.application.alterdatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

/**
 * Guardar el "Alter Database": la BD como estaba al abrir el dialogo (ExplorerKeyEnum.ORIGINAL) y como queda (ExplorerKeyEnum.EDITED), y si ya se
 * confirmo produccion.
 */
public final class AlterDatabaseDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final Map<String, Object> original;
    private final Map<String, Object> edited;
    private final boolean isConfirmed;

    private AlterDatabaseDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(ExplorerKeyEnum.CONNECTION_UUID));
        this.sessionKey = getTrimmedString(primitives.get(ExplorerKeyEnum.SESSION_KEY));
        this.original = getMap(primitives.get(ExplorerKeyEnum.ORIGINAL));
        this.edited = getMap(primitives.get(ExplorerKeyEnum.EDITED));
        this.isConfirmed = getBool(primitives.get(ExplorerKeyEnum.IS_CONFIRMED));
    }

    public static AlterDatabaseDto fromPrimitives(Map<String, Object> primitives) {
        return new AlterDatabaseDto(primitives);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMap(Object value) {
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
