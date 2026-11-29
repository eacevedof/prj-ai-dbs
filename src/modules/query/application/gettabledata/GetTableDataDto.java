package modules.query.application.gettabledata;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

/**
 * La pestaña Datos de una tabla o vista (feature 7): la tabla, el filtro WHERE, el ORDER BY y el limite de filas.
 */
public final class GetTableDataDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String tableName;
    private final String whereFilter;
    private final String orderBy;
    private final int limit;

    private GetTableDataDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.databaseName = getTrimmedString(primitives.get("databaseName"));
        this.tableName = getTrimmedString(primitives.get("tableName"));
        this.whereFilter = getTrimmedString(primitives.get("whereFilter"));
        this.orderBy = getTrimmedString(primitives.get("orderBy"));
        this.limit = getInt(primitives.get("limit"));
    }

    public static GetTableDataDto fromPrimitives(Map<String, Object> primitives) {
        return new GetTableDataDto(primitives);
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
     * La condicion del WHERE sin la palabra WHERE ("" = sin filtro).
     */
    public String getWhereFilter() {
        return whereFilter;
    }

    /**
     * "" = por la clave primaria (TableDataQueryBuilder).
     */
    public String getOrderBy() {
        return orderBy;
    }

    /**
     * 0 = sin limite.
     */
    public int getLimit() {
        return limit;
    }
}
