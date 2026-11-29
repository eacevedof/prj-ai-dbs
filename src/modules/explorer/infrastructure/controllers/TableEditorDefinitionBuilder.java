package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import modules.shared.domain.Primitives;

import modules.explorer.domain.entities.TableColumnEntity;
import modules.explorer.domain.entities.TableDefinitionEntity;
import modules.explorer.domain.entities.TableForeignKeyEntity;
import modules.explorer.domain.entities.TableIndexEntity;

/**
 * Las filas del editor de tablas (TableEditorDialogController) de vuelta a una TableDefinitionEntity: lo que se manda
 * a CreateTableService o AlterTableService y lo que se ensena en la pestaña SQL.
 */
final class TableEditorDefinitionBuilder {

    /**
     * La tabla tal como esta en el dialogo. La PK: si son las mismas columnas que antes, en su orden de antes (una PK
     * compuesta (b, a) no cambia por estar a al principio); si no, en el orden de las columnas.
     */
    TableDefinitionEntity getEditedDefinition(
        TableDefinitionEntity original,
        List<TableEditorColumnRow> columnRows,
        List<TableEditorIndexRow> indexRows,
        List<TableEditorForeignKeyRow> foreignKeyRows,
        TableOptions tableOptions
    ) {
        List<TableColumnEntity> columns = new ArrayList<>();
        Map<String, String> newNamesByOriginal = new HashMap<>();
        List<String> checkedPrimaryKey = new ArrayList<>();
        Set<String> checkedOriginalNames = new LinkedHashSet<>();
        for (TableEditorColumnRow columnRow : columnRows) {
            TableColumnEntity column = columnRow.toEntity();
            columns.add(column);
            if (!column.isNew()) newNamesByOriginal.put(column.getOriginalName(), column.getName());
            if (columnRow.isPrimaryKey.get()) {
                checkedPrimaryKey.add(column.getName());
                checkedOriginalNames.add(column.isNew() ? "\0" + column.getName() : column.getOriginalName());
            }
        }
        List<String> primaryKeyColumns = checkedPrimaryKey;
        if (checkedOriginalNames.equals(new HashSet<>(original.primaryKeyColumns()))) {
            primaryKeyColumns = new ArrayList<>();
            for (String originalName : original.primaryKeyColumns()) primaryKeyColumns.add(newNamesByOriginal.getOrDefault(originalName, originalName));
        }
        List<TableIndexEntity> indexes = new ArrayList<>();
        for (TableEditorIndexRow indexRow : indexRows) indexes.add(getIndexEntity(indexRow));
        List<TableForeignKeyEntity> foreignKeys = new ArrayList<>();
        for (TableEditorForeignKeyRow foreignKeyRow : foreignKeyRows) foreignKeys.add(getForeignKeyEntity(foreignKeyRow));
        return new TableDefinitionEntity(
            tableOptions.tableName(),
            columns,
            primaryKeyColumns,
            indexes,
            foreignKeys,
            tableOptions.engine(),
            tableOptions.collation(),
            tableOptions.comment(),
            tableOptions.autoIncrement(),
            tableOptions.rowFormat()
        );
    }

    private TableIndexEntity getIndexEntity(TableEditorIndexRow indexRow) {
        return TableIndexEntity.fromPrimitives(Primitives.of("originalName", indexRow.originalName, "name", indexRow.name.get().trim(), "indexType", indexRow.indexType.get(), "columns", getList(indexRow.columns.get())));
    }

    private TableForeignKeyEntity getForeignKeyEntity(TableEditorForeignKeyRow foreignKeyRow) {
        return TableForeignKeyEntity.fromPrimitives(Primitives.of(
            "originalName", foreignKeyRow.originalName,
            "name", foreignKeyRow.name.get().trim(),
            "columns", getList(foreignKeyRow.columns.get()),
            "referencedTable", foreignKeyRow.referencedTable.get().trim(),
            "referencedColumns", getList(foreignKeyRow.referencedColumns.get()),
            "onDelete", foreignKeyRow.onDelete.get(),
            "onUpdate", foreignKeyRow.onUpdate.get()
        ));
    }

    private List<String> getList(String commaSeparated) {
        List<String> values = new ArrayList<>();
        for (String value : commaSeparated.split(",")) {
            if (!value.isBlank()) values.add(value.trim());
        }
        return values;
    }

    /**
     * Lo de la tabla que no son filas: el nombre y las opciones de la pestaña Avanzado, ya recortados.
     */
    record TableOptions(String tableName, String engine, String collation, String comment, String autoIncrement, String rowFormat) {
    }
}
