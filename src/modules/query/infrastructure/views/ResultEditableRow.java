package modules.query.infrastructure.views;

import java.util.List;

import javafx.scene.control.TableRow;

/**
 * Una fila de la rejilla editable de ResultGridPane: su estado (nueva, cambiada, borrada) como clase CSS.
 */
final class ResultEditableRow extends TableRow<List<String>> {

    private final ResultGridPane grid;

    ResultEditableRow(ResultGridPane grid) {
        this.grid = grid;
    }

    @Override
    protected void updateItem(List<String> row, boolean isEmpty) {
        super.updateItem(row, isEmpty);
        getStyleClass().removeAll("row-new", "row-modified", "row-deleted");
        if (isEmpty || row == null || grid.editSession == null) return;
        String state = grid.editSession.getState(row);
        if (state != null) getStyleClass().add("row-" + state);
    }
}
