package modules.dbcopy.domain.services;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.dbcopy.domain.enums.DbCopyCellKindEnum;
import modules.dbcopy.domain.enums.DbCopyKeyEnum;

/**
 * Como se leen por paginas las filas de una tabla MySQL (copiar BD y volcado SQL): que columnas, como llega cada celda
 * (texto, binario o BIT) y por que clave se pagina (keyset) o, si no se puede, por OFFSET.
 */
public final class DbCopyPagePlanner {

    private final DbCopySqlBuilder dbCopySqlBuilder;

    private DbCopyPagePlanner() {
        this.dbCopySqlBuilder = DbCopySqlBuilder.getInstance();
    }

    public static DbCopyPagePlanner getInstance() {
        return new DbCopyPagePlanner();
    }

    /**
     * copyableColumns: las filas de DbCopyReaderMysqlRepository.getCopyableColumns (column_name, data_type).
     */
    public List<String> getColumnNames(List<Map<String, Object>> copyableColumns) {
        List<String> columnNames = new ArrayList<>();
        for (Map<String, Object> column : copyableColumns) columnNames.add(getTrimmedString(column.get(DbCopyKeyEnum.COLUMN_NAME)));
        return columnNames;
    }

    /**
     * DbCopyCellKindEnum de cada columna, en el mismo orden.
     */
    public List<String> getCellKinds(List<Map<String, Object>> copyableColumns) {
        List<String> cellKinds = new ArrayList<>();
        for (Map<String, Object> column : copyableColumns) cellKinds.add(getCellKind(getTrimmedString(column.get(DbCopyKeyEnum.DATA_TYPE))));
        return cellKinds;
    }

    /**
     * La clave primaria para paginar por rango; vacia (= por OFFSET) si alguna de sus columnas no se lee (generada) o
     * es BIT.
     */
    public List<String> getKeysetColumns(List<Map<String, Object>> copyableColumns, List<String> primaryKeyColumns) {
        List<String> columnNames = getColumnNames(copyableColumns);
        List<String> cellKinds = getCellKinds(copyableColumns);
        for (String primaryKeyColumn : primaryKeyColumns) {
            int columnIndex = columnNames.indexOf(primaryKeyColumn);
            if (columnIndex == -1 || DbCopyCellKindEnum.BIT.equals(cellKinds.get(columnIndex))) return List.of();
        }
        return primaryKeyColumns;
    }

    /**
     * Los valores de la clave en la ultima fila de la pagina, para pedir la siguiente; vacio si se pagina por OFFSET.
     */
    public List<Object> getLastKeyValues(List<String> columnNames, List<String> keysetColumns, List<List<Object>> rows) {
        if (keysetColumns.isEmpty() || rows.isEmpty()) return List.of();
        List<Object> lastRow = rows.getLast();
        List<Object> keyValues = new ArrayList<>();
        for (String keysetColumn : keysetColumns) keyValues.add(lastRow.get(columnNames.indexOf(keysetColumn)));
        return keyValues;
    }

    private String getCellKind(String dataType) {
        if (dbCopySqlBuilder.isBitDataType(dataType)) return DbCopyCellKindEnum.BIT;
        return dbCopySqlBuilder.isBinaryDataType(dataType) ? DbCopyCellKindEnum.BINARY : DbCopyCellKindEnum.TEXT;
    }
}
