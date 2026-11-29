package modules.query.infrastructure.views;

import java.util.List;

import javafx.collections.ListChangeListener;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.input.MouseButton;

/**
 * Filas enteras en ResultGridPane: la columna del numero de fila (con la casilla de la esquina) y elegir, extender
 * (Mayusculas) o alternar (Ctrl) filas desde ella, como las casillas de SQLyog.
 */
final class ResultGridRowSelection {

    private final ResultGridPane grid;
    private int rowSelectionAnchor = -1;

    ResultGridRowSelection(ResultGridPane grid) {
        this.grid = grid;
    }

    /**
     * La columna del numero de fila, a la izquierda: solo lectura, sin ordenar ni mover, y hace de boton de la fila
     * (clic la selecciona entera; clic derecho, su menu). No esta en COLUMN_INDEX_KEY: no es un dato.
     */
    TableColumn<List<String>, String> getRowNumberColumn() {
        TableColumn<List<String>, String> rowNumberColumn = new TableColumn<>();
        // la esquina (fila y columna), como en SQLyog una casilla: marca o desmarca todo lo que se ve (a medias si solo
        // hay algunas filas); clic derecho, exportar en un formato
        CheckBox cornerCheckBox = new CheckBox();
        cornerCheckBox.setMouseTransparent(true);
        cornerCheckBox.setFocusTraversable(false);
        Label cornerLabel = new Label("#", cornerCheckBox);
        cornerLabel.setMaxWidth(Double.MAX_VALUE);
        cornerLabel.setPrefWidth(60);
        cornerLabel.getStyleClass().add("row-number-corner");
        cornerLabel.setOnMouseClicked(mouseEvent -> {
            if (mouseEvent.getButton() != MouseButton.PRIMARY) return;
            if (cornerCheckBox.isSelected()) {
                grid.resultTableView.getSelectionModel().clearSelection();
                return;
            }
            selectAllRows();
        });
        grid.resultTableView.getSelectionModel().getSelectedCells().addListener((ListChangeListener<TablePosition>) change -> {
            int rowCount = grid.resultTableView.getItems().size();
            long selectedRows = grid.resultTableView.getSelectionModel().getSelectedCells().stream().mapToInt(TablePosition::getRow).distinct().count();
            cornerCheckBox.setIndeterminate(selectedRows > 0 && selectedRows < rowCount);
            cornerCheckBox.setSelected(rowCount > 0 && selectedRows == rowCount);
        });
        rowNumberColumn.setGraphic(cornerLabel);
        rowNumberColumn.setContextMenu(grid.gridMenus.getCornerContextMenu());
        rowNumberColumn.setSortable(false);
        rowNumberColumn.setReorderable(false);
        rowNumberColumn.setEditable(false);
        rowNumberColumn.setResizable(false);
        rowNumberColumn.setPrefWidth(70);
        rowNumberColumn.getStyleClass().add("row-number-column");
        rowNumberColumn.setCellFactory(column -> new ResultRowNumberCell(grid));
        return rowNumberColumn;
    }

    void selectAllRows() {
        TableColumn<List<String>, ?> firstColumn = getFirstDataColumn();
        if (firstColumn == null || grid.resultTableView.getItems().isEmpty()) return;
        grid.resultTableView.getSelectionModel().clearSelection();
        grid.resultTableView.getSelectionModel().selectRange(0, firstColumn, grid.resultTableView.getItems().size() - 1, getLastDataColumn());
        rowSelectionAnchor = 0;
        grid.resultTableView.requestFocus();
    }

    TableColumn<List<String>, ?> getFirstDataColumn() {
        for (TableColumn<List<String>, ?> tableColumn : grid.resultTableView.getVisibleLeafColumns()) {
            if (grid.getDataIndex(tableColumn) >= 0) return tableColumn;
        }
        return null;
    }

    TableColumn<List<String>, ?> getLastDataColumn() {
        List<TableColumn<List<String>, ?>> visibleColumns = grid.resultTableView.getVisibleLeafColumns();
        for (int i = visibleColumns.size() - 1; i >= 0; i--) {
            if (grid.getDataIndex(visibleColumns.get(i)) >= 0) return visibleColumns.get(i);
        }
        return null;
    }

    /**
     * Clic en el numero de fila: la fila entera (todas sus celdas de datos visibles). Mayusculas extiende desde la
     * ultima fila elegida asi; Ctrl la añade o la quita.
     */
    void selectRows(int rowIndex, boolean isRangeExtended, boolean isToggled) {
        TableColumn<List<String>, ?> firstColumn = getFirstDataColumn();
        TableColumn<List<String>, ?> lastColumn = getLastDataColumn();
        if (firstColumn == null) return;
        var selectionModel = grid.resultTableView.getSelectionModel();
        if (isToggled && selectionModel.isSelected(rowIndex, firstColumn)) {
            for (TableColumn<List<String>, ?> tableColumn : grid.resultTableView.getVisibleLeafColumns()) {
                selectionModel.clearSelection(rowIndex, tableColumn);
            }
            return;
        }
        int fromRow = isRangeExtended && rowSelectionAnchor >= 0 ? Math.min(rowSelectionAnchor, rowIndex) : rowIndex;
        int toRow = isRangeExtended && rowSelectionAnchor >= 0 ? Math.max(rowSelectionAnchor, rowIndex) : rowIndex;
        if (!isToggled) selectionModel.clearSelection();
        selectionModel.selectRange(fromRow, firstColumn, toRow, lastColumn);
        grid.resultTableView.getFocusModel().focus(rowIndex, firstColumn);
        if (!isRangeExtended) rowSelectionAnchor = rowIndex;
        grid.resultTableView.requestFocus();
    }

    boolean isRowSelected(int rowIndex) {
        // lo normal (fila elegida por su casilla): su primera celda de datos, sin recorrer toda la seleccion
        TableColumn<List<String>, ?> firstColumn = getFirstDataColumn();
        if (firstColumn != null && grid.resultTableView.getSelectionModel().isSelected(rowIndex, firstColumn)) return true;
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            if (tablePosition.getRow() == rowIndex) return true;
        }
        return false;
    }
}
