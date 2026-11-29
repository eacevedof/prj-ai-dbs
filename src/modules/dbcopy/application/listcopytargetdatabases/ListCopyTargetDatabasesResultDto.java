package modules.dbcopy.application.listcopytargetdatabases;

import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

public final class ListCopyTargetDatabasesResultDto {

    private final List<String> databaseNames;
    private final String targetDatabase;
    private final boolean isNewTargetDatabase;
    private final boolean isSqliteTarget;

    @SuppressWarnings("unchecked")
    private ListCopyTargetDatabasesResultDto(Map<String, Object> primitives) {
        this.databaseNames = List.copyOf((List<String>) primitives.get("databaseNames"));
        this.targetDatabase = getTrimmedString(primitives.get("targetDatabase"));
        this.isNewTargetDatabase = getBool(primitives.get("isNewTargetDatabase"));
        this.isSqliteTarget = getBool(primitives.get("isSqliteTarget"));
    }

    public static ListCopyTargetDatabasesResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ListCopyTargetDatabasesResultDto(primitives);
    }

    /**
     * Las BD que valen de destino (en la misma conexion, sin la de origen).
     */
    public List<String> getDatabaseNames() {
        return databaseNames;
    }

    /**
     * El nombre que se deja escrito en la BD destino.
     */
    public String getTargetDatabase() {
        return targetDatabase;
    }

    /**
     * La BD destino no existe: la copia la creara (en SQLite local, como fichero).
     */
    public boolean isNewTargetDatabase() {
        return isNewTargetDatabase;
    }

    public boolean isSqliteTarget() {
        return isSqliteTarget;
    }
}
