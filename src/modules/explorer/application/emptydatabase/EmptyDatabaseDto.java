package modules.explorer.application.emptydatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class EmptyDatabaseDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final boolean isConfirmed;

    private EmptyDatabaseDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(ExplorerKeyEnum.CONNECTION_UUID));
        this.sessionKey = getTrimmedString(primitives.get(ExplorerKeyEnum.SESSION_KEY));
        this.databaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.DB_NAME));
        this.isConfirmed = getBool(primitives.get(ExplorerKeyEnum.IS_CONFIRMED));
    }

    public static EmptyDatabaseDto fromPrimitives(Map<String, Object> primitives) {
        return new EmptyDatabaseDto(primitives);
    }

    public String getConnectionUuid() {
        return connectionUuid;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    /**
     * En una conexion de produccion: true solo tras escribir el nombre de la BD para confirmarlo.
     */
    public boolean isConfirmed() {
        return isConfirmed;
    }
}
