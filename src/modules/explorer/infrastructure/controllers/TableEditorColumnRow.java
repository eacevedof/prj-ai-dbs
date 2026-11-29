package modules.explorer.infrastructure.controllers;

import java.util.Locale;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import modules.shared.domain.Primitives;

import modules.explorer.domain.entities.TableColumnEntity;

/**
 * Una fila de la pestaña Columnas. Lo que no se ve (juego de caracteres, ON UPDATE) se conserva de la columna leida.
 */
final class TableEditorColumnRow {

    final String originalName;
    final StringProperty name;
    final StringProperty dataType;
    final StringProperty length;
    final StringProperty defaultSql;
    final StringProperty comment;
    final BooleanProperty isPrimaryKey;
    final BooleanProperty isNotNull;
    final BooleanProperty isUnsigned;
    final BooleanProperty isAutoIncrement;
    final BooleanProperty isZerofill;
    final String onUpdateSql;
    final String characterSet;
    final String collation;
    final boolean isGenerated;
    final TableColumnEntity readColumn;

    TableEditorColumnRow(TableColumnEntity column, boolean isPrimaryKey) {
        this.readColumn = column;
        this.originalName = column.getOriginalName();
        this.name = new SimpleStringProperty(column.getName());
        this.dataType = new SimpleStringProperty(column.getDataType());
        this.length = new SimpleStringProperty(column.getLength());
        this.defaultSql = new SimpleStringProperty(column.getDefaultSql());
        this.comment = new SimpleStringProperty(column.getComment());
        this.isPrimaryKey = new SimpleBooleanProperty(isPrimaryKey);
        this.isNotNull = new SimpleBooleanProperty(column.isNotNull());
        this.isUnsigned = new SimpleBooleanProperty(column.isUnsigned());
        this.isAutoIncrement = new SimpleBooleanProperty(column.isAutoIncrement());
        this.isZerofill = new SimpleBooleanProperty(column.isZerofill());
        this.onUpdateSql = column.getOnUpdateSql();
        this.characterSet = column.getCharacterSet();
        this.collation = column.getCollation();
        this.isGenerated = column.isGenerated();
    }

    static TableEditorColumnRow of(TableColumnEntity column, boolean isPrimaryKey) {
        return new TableEditorColumnRow(column, isPrimaryKey);
    }

    static TableEditorColumnRow ofNew() {
        return new TableEditorColumnRow(TableColumnEntity.fromPrimitives(Primitives.of("originalName", "", "name", "", "dataType", "varchar", "length", "255", "isUnsigned", false, "isZerofill", false, "isNotNull", false, "isAutoIncrement", false, "defaultSql", "", "onUpdateSql", "", "characterSet", "", "collation", "", "comment", "", "isGenerated", false)), false);
    }

    /**
     * Una columna calculada sale tal como se leyo: su expresion no se rehace.
     */
    TableColumnEntity toEntity() {
        if (isGenerated) return readColumn;
        return TableColumnEntity.fromPrimitives(Primitives.of(
            "originalName", originalName,
            "name", name.get().trim(),
            "dataType", dataType.get().trim().toLowerCase(Locale.ROOT),
            "length", length.get().trim(),
            "isUnsigned", isUnsigned.get(),
            "isZerofill", isZerofill.get(),
            "isNotNull", isNotNull.get() || isPrimaryKey.get(),
            "isAutoIncrement", isAutoIncrement.get(),
            "defaultSql", defaultSql.get().trim(),
            "onUpdateSql", onUpdateSql,
            "characterSet", characterSet,
            "collation", collation,
            "comment", comment.get(),
            "isGenerated", false
        ));
    }
}
