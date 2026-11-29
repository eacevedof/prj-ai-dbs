package modules.explorer.infrastructure.controllers;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import modules.explorer.domain.entities.TableForeignKeyEntity;

/**
 * Una fila de la pestaña Claves foraneas del editor de tablas (TableEditorDialogController).
 */
final class TableEditorForeignKeyRow {

    final String originalName;
    final StringProperty name;
    final StringProperty columns;
    final StringProperty referencedTable;
    final StringProperty referencedColumns;
    final StringProperty onDelete;
    final StringProperty onUpdate;

    TableEditorForeignKeyRow(String originalName, String name, String columns, String referencedTable, String referencedColumns, String onDelete, String onUpdate) {
        this.originalName = originalName;
        this.name = new SimpleStringProperty(name);
        this.columns = new SimpleStringProperty(columns);
        this.referencedTable = new SimpleStringProperty(referencedTable);
        this.referencedColumns = new SimpleStringProperty(referencedColumns);
        this.onDelete = new SimpleStringProperty(onDelete);
        this.onUpdate = new SimpleStringProperty(onUpdate);
    }

    static TableEditorForeignKeyRow of(TableForeignKeyEntity foreignKey) {
        return new TableEditorForeignKeyRow(
            foreignKey.getOriginalName(), foreignKey.getName(), String.join(", ", foreignKey.getColumns()), foreignKey.getReferencedTable(),
            String.join(", ", foreignKey.getReferencedColumns()), foreignKey.getOnDelete(), foreignKey.getOnUpdate()
        );
    }
}
