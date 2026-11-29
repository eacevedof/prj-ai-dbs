package modules.query.application.gettableeditability;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

/**
 * La rejilla de un SELECT de una sola tabla: sus columnas (en orden) y la tabla de la que salen.
 */
public final class GetTableEditabilityDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String tableName;
    private final List<String> columnNames;

    private GetTableEditabilityDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.databaseName = getTrimmedString(primitives.get("databaseName"));
        this.tableName = getTrimmedString(primitives.get("tableName"));
        List<String> names = new ArrayList<>();
        if (primitives.get("columnNames") instanceof List<?> list) {
            for (Object columnName : list) names.add(getTrimmedString(columnName));
        }
        this.columnNames = List.copyOf(names);
    }

    public static GetTableEditabilityDto fromPrimitives(Map<String, Object> primitives) {
        return new GetTableEditabilityDto(primitives);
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

    public List<String> getColumnNames() {
        return columnNames;
    }
}
