package modules.query.infrastructure.views;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import modules.shared.domain.Primitives;

import modules.query.domain.enums.ResultExportFormatEnum;
import modules.query.domain.entities.ResultExportOptionsEntity;
import modules.query.domain.services.ResultExportFormatter;
import modules.query.infrastructure.controllers.ResultExportDialogController;

/**
 * Sacar filas de ResultGridPane: copiarlas al portapapeles (las celdas elegidas con Ctrl+C, las filas enteras y todo
 * con cabecera, con tabuladores) y exportarlas con el dialogo "Exportar como", tal como se ven.
 */
final class ResultGridRowsExporter {

    private final ResultGridPane grid;

    ResultGridRowsExporter(ResultGridPane grid) {
        this.grid = grid;
    }

    /**
     * El dialogo "Exportar como" con las filas tal como se ven (buscadas, filtradas y ordenadas), las marcadas en la
     * columna 0 y solo las columnas visibles. preselectedFormat: el del menu de la esquina (null = el ultimo usado).
     */
    void exportRows(String preselectedFormat) {
        List<Integer> columnIndexes = getVisibleDataIndexes();
        List<String> exportColumnNames = new ArrayList<>();
        for (int columnIndex : columnIndexes) {
            exportColumnNames.add(grid.columnNames.get(columnIndex));
        }
        List<List<String>> exportRows = new ArrayList<>();
        List<List<String>> markedRows = new ArrayList<>();
        List<List<String>> items = grid.resultTableView.getItems();
        for (int rowIndex = 0; rowIndex < items.size(); rowIndex++) {
            List<String> values = getValues(items.get(rowIndex), columnIndexes);
            exportRows.add(values);
            if (grid.rowSelection.isRowSelected(rowIndex)) markedRows.add(values);
        }
        ResultExportDialogController.open(grid.getScene().getWindow(), preselectedFormat, grid.exportTableName, exportColumnNames, exportRows, markedRows, grid.createTableSqlLoader);
    }

    List<Integer> getVisibleDataIndexes() {
        List<Integer> columnIndexes = new ArrayList<>();
        for (TableColumn<List<String>, ?> tableColumn : grid.resultTableView.getVisibleLeafColumns()) {
            int columnIndex = grid.getDataIndex(tableColumn);
            if (columnIndex >= 0) columnIndexes.add(columnIndex);
        }
        return columnIndexes;
    }

    List<String> getValues(List<String> row, List<Integer> columnIndexes) {
        List<String> values = new ArrayList<>();
        for (int columnIndex : columnIndexes) {
            values.add(columnIndex < row.size() ? row.get(columnIndex) : null);
        }
        return values;
    }

    void copySelectedCells() {
        if (grid.resultTableView.getSelectionModel().getSelectedCells().isEmpty()) return;

        StringBuilder copiedText = new StringBuilder();
        int previousRow = -1;
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            int columnIndex = grid.getDataIndex(tablePosition.getTableColumn());
            if (columnIndex < 0) continue;
            if (previousRow != -1) {
                copiedText.append(tablePosition.getRow() == previousRow ? '\t' : '\n');
            }
            List<String> row = grid.resultTableView.getItems().get(tablePosition.getRow());
            String value = columnIndex < row.size() ? row.get(columnIndex) : null;
            copiedText.append(value == null ? "" : value);
            previousRow = tablePosition.getRow();
        }
        putInClipboard(copiedText.toString());
    }

    /**
     * Las filas enteras (columnas visibles) de las celdas seleccionadas, separadas por tabuladores.
     */
    void copySelectedRows() {
        Set<Integer> rowIndexes = new TreeSet<>();
        for (TablePosition<?, ?> tablePosition : grid.resultTableView.getSelectionModel().getSelectedCells()) {
            rowIndexes.add(tablePosition.getRow());
        }
        List<Integer> columnIndexes = getVisibleDataIndexes();
        StringBuilder copiedText = new StringBuilder();
        for (int rowIndex : rowIndexes) {
            copiedText.append(getTsvLine(getValues(grid.resultTableView.getItems().get(rowIndex), columnIndexes))).append('\n');
        }
        putInClipboard(copiedText.toString());
    }

    /**
     * Todas las filas que se ven, con los nombres de columna en la primera linea, separadas por tabuladores (TSV): la
     * coma choca con los datos y el tabulador casi nunca, y Excel u hojas de calculo lo pegan ya en columnas. Comillas
     * dobles solo si hacen falta (el valor lleva un tabulador, comilla o salto); NULL va vacio.
     */
    void copyAllRows() {
        List<Integer> columnIndexes = getVisibleDataIndexes();
        List<String> headerNames = new ArrayList<>();
        for (int columnIndex : columnIndexes) {
            headerNames.add(grid.columnNames.get(columnIndex));
        }
        List<List<String>> rows = new ArrayList<>();
        for (List<String> row : grid.resultTableView.getItems()) {
            rows.add(getValues(row, columnIndexes));
        }
        ResultExportOptionsEntity csvOptions = ResultExportOptionsEntity.fromPrimitives(Primitives.of(
            "fieldsTerminatedBy", "\\t",
            "nullReplacedBy", ResultExportOptionsEntity.NONE,
            "isHeaderIncluded", true
        ));
        putInClipboard(ResultExportFormatter.getInstance().getFormatted(ResultExportFormatEnum.CSV, headerNames, rows, csvOptions));
    }

    private String getTsvLine(List<String> values) {
        List<String> cells = new ArrayList<>();
        for (String value : values) {
            cells.add(value == null ? "" : value);
        }
        return String.join("\t", cells);
    }

    void putInClipboard(String text) {
        ClipboardContent clipboardContent = new ClipboardContent();
        clipboardContent.putString(text);
        Clipboard.getSystemClipboard().setContent(clipboardContent);
    }
}
