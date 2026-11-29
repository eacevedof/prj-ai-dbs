package modules.query.infrastructure.views;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javafx.scene.control.TablePosition;

import modules.query.domain.enums.TableEditRowStateEnum;

/**
 * Editar en la rejilla editable de ResultGridPane (feature 6): añadir, duplicar y borrar filas, poner NULL, vacio o
 * DEFAULT en las celdas elegidas y editar la que tiene el foco. Los cambios los guarda la TableEditSession.
 */
final class ResultGridEditing {

    private final ResultGridPane grid;

    ResultGridEditing(ResultGridPane grid) {
        this.grid = grid;
    }

    void addNewRow() {
        if (grid.editSession == null) return;
        List<String> row = grid.editSession.newRow();
        grid.searchField.clear();
        grid.sourceRows.add(row);
        grid.resultTableView.scrollTo(row);
        grid.resultTableView.getSelectionModel().clearAndSelect(grid.resultTableView.getItems().indexOf(row), grid.rowSelection.getFirstDataColumn());
        grid.afterEdit();
    }

    void duplicateSelectedRow() {
        List<String> selectedRow = grid.getFocusedRow();
        if (grid.editSession == null || selectedRow == null) return;
        List<String> row = grid.editSession.duplicateRow(selectedRow);
        grid.sourceRows.add(grid.sourceRows.indexOf(selectedRow) + 1, row);
        grid.resultTableView.getSelectionModel().clearAndSelect(grid.resultTableView.getItems().indexOf(row), grid.rowSelection.getFirstDataColumn());
        grid.afterEdit();
    }

    /**
     * Las filas nuevas desaparecen; las que vienen del servidor quedan tachadas hasta guardar (Supr vuelve a marcarlas).
     */
    void deleteSelectedRows() {
        if (grid.editSession == null) return;
        Set<List<String>> selectedRows = new LinkedHashSet<>();
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            selectedRows.add(grid.resultTableView.getItems().get(tablePosition.getRow()));
        }
        for (List<String> row : selectedRows) {
            if (TableEditRowStateEnum.STATE_DELETED.equals(grid.editSession.getState(row))) {
                grid.editSession.undeleteRow(row);
                continue;
            }
            if (grid.editSession.deleteRow(row)) grid.sourceRows.remove(row);
        }
        grid.afterEdit();
    }

    void setSelectedCellsDefault() {
        if (grid.editSession == null || !grid.isDefaultSupported) return;
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            int columnIndex = grid.getDataIndex(tablePosition.getTableColumn());
            if (columnIndex < 0 || grid.readOnlyColumnIndexes.contains(columnIndex)) continue;
            grid.editSession.setDefault(grid.resultTableView.getItems().get(tablePosition.getRow()), columnIndex);
        }
        grid.afterEdit();
    }

    void setSelectedCellsValue(String value) {
        if (grid.editSession == null) return;
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            int columnIndex = grid.getDataIndex(tablePosition.getTableColumn());
            if (columnIndex < 0 || grid.readOnlyColumnIndexes.contains(columnIndex)) continue;
            grid.editSession.setValue(grid.resultTableView.getItems().get(tablePosition.getRow()), columnIndex, value);
        }
        grid.afterEdit();
    }

    void editFocusedCell() {
        TablePosition<List<String>, ?> focusedCell = grid.resultTableView.getFocusModel().getFocusedCell();
        if (focusedCell == null || focusedCell.getTableColumn() == null || focusedCell.getRow() < 0) return;
        grid.resultTableView.edit(focusedCell.getRow(), focusedCell.getTableColumn());
    }
}
