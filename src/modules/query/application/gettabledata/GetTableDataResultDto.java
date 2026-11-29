package modules.query.application.gettabledata;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

public final class GetTableDataResultDto {

    private final String selectSql;
    private final boolean hasResultSet;
    private final List<String> columnNames;
    private final List<List<String>> rows;
    private final boolean isTruncated;
    private final long elapsedMs;
    private final Map<String, Object> editability;

    @SuppressWarnings("unchecked")
    private GetTableDataResultDto(Map<String, Object> primitives) {
        this.selectSql = getTrimmedString(primitives.get("selectSql"));
        this.hasResultSet = getBool(primitives.get("hasResultSet"));
        Object columnNamesValue = primitives.get("columnNames");
        this.columnNames = columnNamesValue instanceof List<?> list ? List.copyOf((List<String>) list) : List.of();
        // las celdas pueden ser null (NULL de la BD): List.copyOf no las admite
        Object rowsValue = primitives.get("rows");
        this.rows = rowsValue instanceof List<?> list ? new ArrayList<>((List<List<String>>) list) : List.of();
        this.isTruncated = getBool(primitives.get("isTruncated"));
        this.elapsedMs = primitives.get("elapsedMs") instanceof Number number ? number.longValue() : 0;
        Object editabilityValue = primitives.get("editability");
        this.editability = editabilityValue instanceof Map<?, ?> map ? Map.copyOf((Map<String, Object>) map) : Map.of();
    }

    public static GetTableDataResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetTableDataResultDto(primitives);
    }

    /**
     * El SELECT que se lanzo (se ensena bajo la rejilla).
     */
    public String getSelectSql() {
        return selectSql;
    }

    public boolean hasResultSet() {
        return hasResultSet;
    }

    public List<String> getColumnNames() {
        return columnNames;
    }

    public List<List<String>> getRows() {
        return rows;
    }

    /**
     * true: se llego al limite (puede haber mas filas).
     */
    public boolean isTruncated() {
        return isTruncated;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    /**
     * Las claves de TableEditabilityEntity.toPrimitives: si la rejilla se edita y con que.
     */
    public Map<String, Object> getEditability() {
        return editability;
    }
}
