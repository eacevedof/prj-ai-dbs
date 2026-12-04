package modules.explorer.application.droptables;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class DropTablesDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final List<String> tableNames;
    private final boolean isConfirmed;

    private DropTablesDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(ExplorerKeyEnum.CONNECTION_UUID));
        this.sessionKey = getTrimmedString(primitives.get(ExplorerKeyEnum.SESSION_KEY));
        this.databaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.DB_NAME));
        List<String> trimmedTableNames = new ArrayList<>();
        if (primitives.get(ExplorerKeyEnum.TABLE_NAMES) instanceof List<?> rawTableNames) {
            for (Object rawTableName : rawTableNames) trimmedTableNames.add(getTrimmedString(rawTableName));
        }
        this.tableNames = List.copyOf(trimmedTableNames);
        this.isConfirmed = getBool(primitives.get(ExplorerKeyEnum.IS_CONFIRMED));
    }

    public static DropTablesDto fromPrimitives(Map<String, Object> primitives) {
        return new DropTablesDto(primitives);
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
     * Las tablas elegidas en el arbol, todas de databaseName, solo recortadas: los vacios y repetidos los quita el servicio.
     */
    public List<String> getTableNames() {
        return tableNames;
    }

    /**
     * En una conexion de produccion: true solo tras escribir el nombre de la BD para confirmarlo.
     */
    public boolean isConfirmed() {
        return isConfirmed;
    }
}
