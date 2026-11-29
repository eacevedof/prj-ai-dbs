package modules.query.domain.services;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

import modules.query.domain.enums.TableColumnMetaEnum;
import modules.query.domain.enums.TableReadOnlyReasonEnum;
import modules.query.domain.entities.TableEditabilityEntity;

/**
 * Feature 6: si una rejilla (sus columnas, en orden) se puede editar contra su tabla, como SQLyog. Hace falta que la
 * tabla exista y tenga clave primaria, que el resultado traiga la clave entera, que todas sus columnas sean de la tabla
 * y sin repetir, y que la clave no sea binaria. BLOB, BIT, binarias, geometria y calculadas quedan de solo lectura.
 */
public final class TableEditabilityChecker {

    private TableEditabilityChecker() {
    }

    public static TableEditabilityChecker getInstance() {
        return new TableEditabilityChecker();
    }

    /**
     * columnNames: las de la rejilla; tableColumns: las de la tabla (las del arbol), con las claves de ExplorerKeyEnum.
     */
    public TableEditabilityEntity getTableEditability(List<String> columnNames, List<Map<String, Object>> tableColumns) {
        Set<String> tableColumnNames = new HashSet<>();
        Set<String> autoIncrementColumns = new LinkedHashSet<>();
        Set<String> readOnlyColumns = new HashSet<>();
        for (Map<String, Object> tableColumn : tableColumns) {
            String columnName = getTrimmedString(tableColumn.get(ExplorerKeyEnum.COLUMN_NAME));
            String extra = getTrimmedString(tableColumn.get(ExplorerKeyEnum.EXTRA));
            tableColumnNames.add(columnName);
            if (extra.contains(TableColumnMetaEnum.EXTRA_AUTO_INCREMENT)) autoIncrementColumns.add(columnName);
            boolean isReadOnlyType = TableColumnMetaEnum.READ_ONLY_DATA_TYPES.contains(getTrimmedString(tableColumn.get(ExplorerKeyEnum.DATA_TYPE)));
            if (isReadOnlyType || extra.contains(TableColumnMetaEnum.EXTRA_GENERATED)) readOnlyColumns.add(columnName);
        }
        List<String> primaryKeyColumns = getPrimaryKeyColumns(tableColumns);

        List<Integer> readOnlyColumnIndexes = new ArrayList<>();
        for (int i = 0; i < columnNames.size(); i++) {
            if (readOnlyColumns.contains(columnNames.get(i))) readOnlyColumnIndexes.add(i);
        }
        return TableEditabilityEntity.fromPrimitives(Primitives.of(
            "readOnlyReason", getReadOnlyReason(columnNames, tableColumnNames, primaryKeyColumns, readOnlyColumns),
            "primaryKeyColumns", primaryKeyColumns,
            "autoIncrementColumns", List.copyOf(autoIncrementColumns),
            "readOnlyColumnIndexes", readOnlyColumnIndexes
        ));
    }

    /**
     * Las columnas de la clave primaria, en su orden (las marcadas con COLUMN_KEY = PRI).
     */
    public List<String> getPrimaryKeyColumns(List<Map<String, Object>> tableColumns) {
        Set<String> primaryKeyColumns = new LinkedHashSet<>();
        for (Map<String, Object> tableColumn : tableColumns) {
            if (!TableColumnMetaEnum.KEY_PRIMARY.equals(getTrimmedString(tableColumn.get(ExplorerKeyEnum.COLUMN_KEY)))) continue;
            primaryKeyColumns.add(getTrimmedString(tableColumn.get(ExplorerKeyEnum.COLUMN_NAME)));
        }
        return List.copyOf(primaryKeyColumns);
    }

    private String getReadOnlyReason(
        List<String> columnNames,
        Set<String> tableColumnNames,
        List<String> primaryKeyColumns,
        Set<String> readOnlyColumns
    ) {
        if (tableColumnNames.isEmpty()) return TableReadOnlyReasonEnum.TABLE_NOT_FOUND;
        if (primaryKeyColumns.isEmpty()) return TableReadOnlyReasonEnum.NO_PRIMARY_KEY;
        if (new HashSet<>(columnNames).size() != columnNames.size()) return TableReadOnlyReasonEnum.REPEATED_COLUMNS;
        if (!tableColumnNames.containsAll(columnNames)) return TableReadOnlyReasonEnum.NOT_TABLE_COLUMNS;
        if (!columnNames.containsAll(primaryKeyColumns)) return TableReadOnlyReasonEnum.PRIMARY_KEY_MISSING;
        for (String primaryKeyColumn : primaryKeyColumns) {
            if (readOnlyColumns.contains(primaryKeyColumn)) return TableReadOnlyReasonEnum.BINARY_PRIMARY_KEY;
        }
        return TableReadOnlyReasonEnum.NONE;
    }
}
