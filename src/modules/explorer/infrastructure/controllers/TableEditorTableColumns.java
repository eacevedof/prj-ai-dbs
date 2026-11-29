package modules.explorer.infrastructure.controllers;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.StringProperty;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.cell.CheckBoxTableCell;
import javafx.scene.control.cell.ComboBoxTableCell;

import static core.config.Global.__;

import modules.explorer.domain.enums.ForeignKeyActionEnum;
import modules.explorer.domain.enums.TableIndexTypeEnum;

/**
 * Las columnas de las tres rejillas del editor de tablas (TableEditorDialogController): Columnas, Indices y Claves
 * foraneas, con celdas de texto que guardan al salir (TableEditorTextCell), casillas y desplegables. Guarda las que se
 * esconden fuera de MySQL.
 */
final class TableEditorTableColumns {

    TableColumn<TableEditorColumnRow, Boolean> unsignedTableColumn;
    TableColumn<TableEditorColumnRow, Boolean> zerofillTableColumn;
    TableColumn<TableEditorIndexRow, String> indexTypeTableColumn;

    void setupColumnsTable(TableView<TableEditorColumnRow> columnsTableView) {
        Predicate<TableEditorColumnRow> isEditable = columnRow -> !columnRow.isGenerated;
        unsignedTableColumn = getCheckColumn(__("Sin signo"), columnRow -> columnRow.isUnsigned);
        zerofillTableColumn = getCheckColumn(__("Ceros"), columnRow -> columnRow.isZerofill);
        columnsTableView.getColumns().setAll(List.of(
            getTextColumn(__("Nombre"), columnRow -> columnRow.name, 150, isEditable),
            getTextColumn(__("Tipo"), columnRow -> columnRow.dataType, 110, isEditable),
            getTextColumn(__("Longitud/valores"), columnRow -> columnRow.length, 120, isEditable),
            getTextColumn(__("Default"), columnRow -> columnRow.defaultSql, 140, isEditable),
            getCheckColumn("PK", columnRow -> columnRow.isPrimaryKey),
            getCheckColumn(__("No nulo"), columnRow -> columnRow.isNotNull),
            unsignedTableColumn,
            getCheckColumn(__("Auto incr."), columnRow -> columnRow.isAutoIncrement),
            zerofillTableColumn,
            getTextColumn(__("Comentario"), columnRow -> columnRow.comment, 200, isEditable)
        ));
        columnsTableView.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
    }

    void setupIndexesTable(TableView<TableEditorIndexRow> indexesTableView) {
        indexTypeTableColumn = new TableColumn<>(__("Tipo"));
        indexTypeTableColumn.setCellValueFactory(cellData -> cellData.getValue().indexType);
        indexTypeTableColumn.setCellFactory(ComboBoxTableCell.forTableColumn(TableIndexTypeEnum.VALUES.toArray(String[]::new)));
        indexTypeTableColumn.setPrefWidth(120);
        indexesTableView.getColumns().setAll(List.of(
            getTextColumn(__("Nombre"), indexRow -> indexRow.name, 220, indexRow -> true),
            indexTypeTableColumn,
            getTextColumn(__("Columnas"), indexRow -> indexRow.columns, 400, indexRow -> true)
        ));
    }

    void setupForeignKeysTable(TableView<TableEditorForeignKeyRow> foreignKeysTableView) {
        foreignKeysTableView.getColumns().setAll(List.of(
            getTextColumn(__("Nombre"), foreignKeyRow -> foreignKeyRow.name, 170, foreignKeyRow -> true),
            getTextColumn(__("Columnas"), foreignKeyRow -> foreignKeyRow.columns, 160, foreignKeyRow -> true),
            getTextColumn(__("Tabla referida"), foreignKeyRow -> foreignKeyRow.referencedTable, 160, foreignKeyRow -> true),
            getTextColumn(__("Columnas referidas"), foreignKeyRow -> foreignKeyRow.referencedColumns, 160, foreignKeyRow -> true),
            getActionColumn("ON DELETE", foreignKeyRow -> foreignKeyRow.onDelete),
            getActionColumn("ON UPDATE", foreignKeyRow -> foreignKeyRow.onUpdate)
        ));
    }

    private <S> TableColumn<S, String> getTextColumn(String title, Function<S, StringProperty> property, double width, Predicate<S> isEditable) {
        TableColumn<S, String> tableColumn = new TableColumn<>(title);
        tableColumn.setCellValueFactory(cellData -> property.apply(cellData.getValue()));
        tableColumn.setCellFactory(column -> new TableEditorTextCell<>(isEditable));
        tableColumn.setPrefWidth(width);
        tableColumn.setSortable(false);
        return tableColumn;
    }

    private <S> TableColumn<S, Boolean> getCheckColumn(String title, Function<S, BooleanProperty> property) {
        TableColumn<S, Boolean> tableColumn = new TableColumn<>(title);
        tableColumn.setCellValueFactory(cellData -> property.apply(cellData.getValue()));
        tableColumn.setCellFactory(CheckBoxTableCell.forTableColumn(tableColumn));
        tableColumn.setPrefWidth(70);
        tableColumn.setSortable(false);
        return tableColumn;
    }

    private TableColumn<TableEditorForeignKeyRow, String> getActionColumn(String title, Function<TableEditorForeignKeyRow, StringProperty> property) {
        TableColumn<TableEditorForeignKeyRow, String> tableColumn = new TableColumn<>(title);
        tableColumn.setCellValueFactory(cellData -> property.apply(cellData.getValue()));
        tableColumn.setCellFactory(ComboBoxTableCell.forTableColumn(ForeignKeyActionEnum.VALUES.toArray(String[]::new)));
        tableColumn.setPrefWidth(110);
        tableColumn.setSortable(false);
        return tableColumn;
    }
}
