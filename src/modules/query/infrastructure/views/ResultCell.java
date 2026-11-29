package modules.query.infrastructure.views;

import java.util.List;

import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;

import modules.query.domain.enums.TableEditRowStateEnum;
import modules.query.infrastructure.components.ResultTextFormatter;

/**
 * Una celda: NULL se ve como (NULL) en gris, distinto de la cadena vacia; los textos largos y multilinea se ven
 * recortados en una linea (el valor entero, en el visor). En solo lectura el doble clic abre el visor; en la rejilla
 * editable, edita (Enter confirma, Esc cancela; vaciar una celda NULL la deja NULL).
 */
final class ResultCell extends TableCell<List<String>, String> {

    private static final int MAX_CELL_TEXT = 500;
    private static final String DEFAULT_TEXT = "(DEFAULT)";

    private final ResultGridPane grid;

    private TextField editField;

    ResultCell(ResultGridPane grid) {
        this.grid = grid;
        setOnMouseClicked(mouseEvent -> {
            if (mouseEvent.getButton() != MouseButton.PRIMARY || mouseEvent.getClickCount() != 2 || isEmpty()) return;
            if (grid.editSession != null && getTableColumn().isEditable()) {
                getTableView().edit(getIndex(), getTableColumn());
                return;
            }
            grid.onCellOpened.open(String.valueOf(getTableColumn().getUserData()), getItem());
        });
    }

    @Override
    public void startEdit() {
        if (grid.editSession == null || !getTableColumn().isEditable()) return;
        List<String> row = getTableRow() == null ? null : getTableRow().getItem();
        if (row != null && TableEditRowStateEnum.STATE_DELETED.equals(grid.editSession.getState(row))) return;
        super.startEdit();
        if (!isEditing()) return;
        String originalValue = getItem();
        editField = new TextField(originalValue == null ? "" : originalValue);
        editField.setOnAction(actionEvent -> commitEdit(originalValue == null && editField.getText().isEmpty() ? null : editField.getText()));
        editField.setOnKeyPressed(keyEvent -> {
            if (keyEvent.getCode() == KeyCode.ESCAPE) cancelEdit();
        });
        setText(null);
        setGraphic(editField);
        editField.selectAll();
        editField.requestFocus();
    }

    @Override
    public void cancelEdit() {
        super.cancelEdit();
        setGraphic(null);
        showValue(getItem());
    }

    @Override
    public void commitEdit(String newValue) {
        super.commitEdit(newValue);
        setGraphic(null);
    }

    @Override
    protected void updateItem(String value, boolean isEmpty) {
        super.updateItem(value, isEmpty);
        if (isEmpty) {
            getStyleClass().removeAll("null-cell", "json-cell");
            setText(null);
            setGraphic(null);
            return;
        }
        if (isEditing()) return;
        setGraphic(null);
        showValue(value);
    }

    private void showValue(String value) {
        getStyleClass().removeAll("null-cell", "json-cell");
        List<String> row = getTableRow() == null ? null : getTableRow().getItem();
        if (grid.editSession != null && row != null && grid.editSession.isDefault(row, grid.getDataIndex(getTableColumn()))) {
            setText(DEFAULT_TEXT);
            getStyleClass().add("null-cell");
            return;
        }
        if (value == null) {
            setText(ResultTextFormatter.NULL_TEXT);
            getStyleClass().add("null-cell");
            return;
        }
        String trimmed = value.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) getStyleClass().add("json-cell");
        String oneLine = value.replace('\n', ' ').replace('\r', ' ');
        setText(oneLine.length() > MAX_CELL_TEXT ? oneLine.substring(0, MAX_CELL_TEXT) + "..." : oneLine);
    }
}
