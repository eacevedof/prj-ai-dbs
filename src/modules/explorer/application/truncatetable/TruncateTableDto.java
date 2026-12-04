package modules.explorer.application.truncatetable;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class TruncateTableDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String tableName;
    private final boolean isConfirmed;

    private TruncateTableDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(ExplorerKeyEnum.CONNECTION_UUID));
        this.sessionKey = getTrimmedString(primitives.get(ExplorerKeyEnum.SESSION_KEY));
        this.databaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.DB_NAME));
        this.tableName = getTrimmedString(primitives.get(ExplorerKeyEnum.TABLE_NAME));
        this.isConfirmed = getBool(primitives.get(ExplorerKeyEnum.IS_CONFIRMED));
    }

    public static TruncateTableDto fromPrimitives(Map<String, Object> primitives) {
        return new TruncateTableDto(primitives);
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

    public String getTableName() {
        return tableName;
    }

    /**
     * En una conexion de produccion: true solo tras escribir el nombre de la tabla para confirmarlo.
     */
    public boolean isConfirmed() {
        return isConfirmed;
    }
}
