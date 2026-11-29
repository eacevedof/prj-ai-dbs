package modules.query.infrastructure.views;

import java.util.List;

import javafx.collections.ListChangeListener;
import javafx.scene.control.CheckBox;
import javafx.scene.control.TableCell;
import javafx.scene.control.TablePosition;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;

import modules.query.domain.enums.TableEditRowStateEnum;

/**
 * El numero de la fila tal como se ve (1, 2, 3... tras buscar y ordenar); "*" en una fila nueva sin guardar.
 */
final class ResultRowNumberCell extends TableCell<List<String>, String> {

    private final ResultGridPane grid;
    private final CheckBox rowCheckBox = new CheckBox();

    ResultRowNumberCell(ResultGridPane grid) {
        this.grid = grid;
        getStyleClass().add("row-number-cell");
        setContextMenu(grid.rowNumberContextMenu);
        // la casilla solo pinta: el clic lo trata la celda entera
        rowCheckBox.setMouseTransparent(true);
        rowCheckBox.setFocusTraversable(false);
        grid.resultTableView.getSelectionModel().getSelectedCells().addListener(
            (ListChangeListener<TablePosition>) change -> refreshCheckBox()
        );
        addEventFilter(MouseEvent.MOUSE_PRESSED, mouseEvent -> {
            if (isEmpty()) return;
            // como las casillas de SQLyog: cada clic añade o quita la fila; con Mayusculas, el rango
            if (mouseEvent.getButton() == MouseButton.PRIMARY) {
                grid.rowSelection.selectRows(getIndex(), mouseEvent.isShiftDown(), true);
            }
            // clic derecho sobre una fila no elegida: pasa a ser la elegida antes de abrir el menu
            else if (mouseEvent.getButton() == MouseButton.SECONDARY && !grid.rowSelection.isRowSelected(getIndex())) {
                grid.rowSelection.selectRows(getIndex(), false, false);
            }
            mouseEvent.consume();
        });
    }

    @Override
    protected void updateItem(String value, boolean isEmpty) {
        super.updateItem(value, isEmpty);
        List<String> row = isEmpty || getTableRow() == null ? null : getTableRow().getItem();
        if (row == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        boolean isNewRow = grid.editSession != null && TableEditRowStateEnum.STATE_NEW.equals(grid.editSession.getState(row));
        setText(isNewRow ? "*" : String.valueOf(getIndex() + 1));
        setGraphic(rowCheckBox);
        refreshCheckBox();
    }

    private void refreshCheckBox() {
        rowCheckBox.setSelected(!isEmpty() && getTableRow() != null && getTableRow().getItem() != null && grid.rowSelection.isRowSelected(getIndex()));
    }
}
