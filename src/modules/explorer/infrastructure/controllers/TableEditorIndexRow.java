package modules.explorer.infrastructure.controllers;

import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import modules.explorer.domain.entities.TableIndexEntity;

/**
 * Una fila de la pestaña Indices del editor de tablas (TableEditorDialogController); columns, separadas por comas.
 */
final class TableEditorIndexRow {

    final String originalName;
    final StringProperty name;
    final StringProperty indexType;
    final StringProperty columns;

    TableEditorIndexRow(String originalName, String name, String indexType, String columns) {
        this.originalName = originalName;
        this.name = new SimpleStringProperty(name);
        this.indexType = new SimpleStringProperty(indexType);
        this.columns = new SimpleStringProperty(columns);
    }

    static TableEditorIndexRow of(TableIndexEntity index) {
        return new TableEditorIndexRow(index.getOriginalName(), index.getName(), index.getIndexType(), String.join(", ", index.getColumns()));
    }
}
