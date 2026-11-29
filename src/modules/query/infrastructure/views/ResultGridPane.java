package modules.query.infrastructure.views;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;
import java.util.function.Predicate;

import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.geometry.Pos;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Label;
import javafx.scene.control.SelectionMode;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TablePosition;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import static core.config.Global.__;

import modules.query.domain.services.TableEditSession;

/**
 * Una rejilla de resultado (feature 42): buscar en todas las columnas a la vez, ocultar/mostrar columnas (menu "+" de
 * la cabecera) y copiar celdas con Ctrl+C. El texto buscado y las columnas ocultas los guarda quien la crea, asi se
 * conservan al volver a ejecutar. Doble clic en una celda: onCellOpened (el visor de la feature 43). Clic en la cabecera
 * ordena; el menu contextual es el de SQLyog (editar, NULL/vacio/DEFAULT, quitar orden, Filtro, Exportar, Copiar).
 * <p>
 * Es la vista y su estado (de paquete: lo leen sus partes); en este paquete, ResultGridMenus (menus contextuales),
 * ResultGridEditing (editar), ResultGridRowsExporter (copiar y exportar), ResultGridRowSelection (filas enteras desde
 * su numero), ResultGridRowMatcher (ordenar, buscar y filtrar) y las celdas ResultCell, ResultRowNumberCell y
 * ResultEditableRow.
 */
public final class ResultGridPane extends VBox {

    private static final String COLUMN_INDEX_KEY = "aidbs.columnIndex";

    // lo leen las partes de la rejilla (mismo paquete)
    final TextField searchField = new TextField();
    final TableView<List<String>> resultTableView = new TableView<>();
    final ObservableList<List<String>> sourceRows;
    final List<String> columnNames;
    TableEditSession editSession;
    // por que no se edita (sale en el menu en lugar de las opciones de editar); vacio = el aviso general
    String readOnlyReason = "";
    boolean isDefaultSupported;
    Set<Integer> readOnlyColumnIndexes = Set.of();
    Runnable onEdited = () -> { };
    String exportTableName = "resultado";
    Callable<String> createTableSqlLoader;
    // guardar y cancelar los cambios los hace quien crea la rejilla (la pestaña Datos); sin ellos, el menu los apaga
    Runnable onSaveRequested;
    Runnable onDiscardRequested;
    // filtro del menu contextual: por defecto, sobre las filas cargadas; la pestaña Datos lo pasa a su WHERE
    ColumnFilterHandler onColumnFilter = this::applyColumnFilter;
    Runnable onColumnFilterReset = () -> applyColumnFilter(null, null, null);
    // por defecto, el visor de la celda (feature 43)
    CellOpenedHandler onCellOpened = (columnName, value) -> CellViewer.getInstance().show(
        getScene().getWindow(), columnName, value
    );
    final ResultGridRowMatcher rowMatcher = new ResultGridRowMatcher();
    final ResultGridRowSelection rowSelection = new ResultGridRowSelection(this);
    final ResultGridRowsExporter rowsExporter = new ResultGridRowsExporter(this);
    final ResultGridEditing gridEditing = new ResultGridEditing(this);
    final ResultGridMenus gridMenus = new ResultGridMenus(this);
    // la columna del numero de fila: menu compartido por sus celdas
    final ContextMenu rowNumberContextMenu = gridMenus.getRowNumberContextMenu();

    private final Label rowCountLabel = new Label();
    private final FilteredList<List<String>> filteredRows;
    private final SortedList<List<String>> sortedRows;
    private Predicate<List<String>> columnFilterPredicate;
    private Consumer<String> onSearchChanged = searchText -> { };
    private Consumer<Set<String>> onHiddenColumnsChanged = hiddenColumnNames -> { };

    /**
     * El nombre de la columna y el valor (null = NULL) de la celda abierta con doble clic.
     */
    @FunctionalInterface
    public interface CellOpenedHandler {
        void open(String columnName, String value);
    }

    /**
     * Submenu Filtro: la columna, el operador (GridFilterOperatorEnum) y el valor de la celda (null = NULL).
     */
    @FunctionalInterface
    public interface ColumnFilterHandler {
        void filter(String columnName, String operator, String value);
    }

    private ResultGridPane(List<String> columnNames, List<List<String>> rows, String searchText, Set<String> hiddenColumnNames) {
        getStyleClass().add("result-grid");
        this.columnNames = List.copyOf(columnNames);
        sourceRows = FXCollections.observableArrayList(rows);
        filteredRows = new FilteredList<>(sourceRows);
        sortedRows = new SortedList<>(filteredRows);

        searchField.setPromptText(__("Buscar en todas las columnas"));
        searchField.setText(searchText);
        HBox.setHgrow(searchField, Priority.ALWAYS);
        HBox searchBar = new HBox(8, searchField, rowCountLabel);
        searchBar.setAlignment(Pos.CENTER_LEFT);
        searchBar.getStyleClass().add("result-grid-bar");

        buildColumns(columnNames, hiddenColumnNames);
        resultTableView.setItems(sortedRows);
        // clic en la cabecera: ascendente, descendente y sin ordenar (como SQLyog)
        sortedRows.comparatorProperty().bind(resultTableView.comparatorProperty());
        resultTableView.setTableMenuButtonVisible(true);
        resultTableView.getSelectionModel().setCellSelectionEnabled(true);
        resultTableView.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        resultTableView.setOnKeyPressed(keyEvent -> {
            if (keyEvent.isShortcutDown() && keyEvent.isShiftDown() && keyEvent.getCode() == KeyCode.E) {
                rowsExporter.exportRows(null);
                keyEvent.consume();
            }
            else if (keyEvent.isShortcutDown() && keyEvent.getCode() == KeyCode.C) {
                rowsExporter.copySelectedCells();
                keyEvent.consume();
            }
        });
        resultTableView.setContextMenu(gridMenus.getGridContextMenu());
        VBox.setVgrow(resultTableView, Priority.ALWAYS);
        getChildren().addAll(searchBar, resultTableView);

        searchField.textProperty().addListener((observable, oldText, newText) -> {
            applySearch(newText);
            onSearchChanged.accept(newText);
        });
        applySearch(searchText);
    }

    /**
     * Una rejilla nueva por resultado. searchText NO se recorta: es lo que el usuario escribio en el buscador.
     */
    public static ResultGridPane getInstance(List<String> columnNames, List<List<String>> rows, String searchText, Set<String> hiddenColumnNames) {
        return new ResultGridPane(columnNames, rows, searchText, hiddenColumnNames);
    }

    public void setOnSearchChanged(Consumer<String> onSearchChanged) {
        this.onSearchChanged = onSearchChanged;
    }

    public void setOnHiddenColumnsChanged(Consumer<Set<String>> onHiddenColumnsChanged) {
        this.onHiddenColumnsChanged = onHiddenColumnsChanged;
    }

    public void setOnCellOpened(CellOpenedHandler onCellOpened) {
        this.onCellOpened = onCellOpened;
    }

    public void setOnSaveRequested(Runnable onSaveRequested) {
        this.onSaveRequested = onSaveRequested;
    }

    public void setOnDiscardRequested(Runnable onDiscardRequested) {
        this.onDiscardRequested = onDiscardRequested;
    }

    /**
     * El motivo por el que esta rejilla no se edita ("Solo lectura: ..."), para el menu contextual.
     */
    public void setReadOnlyReason(String readOnlyReason) {
        this.readOnlyReason = readOnlyReason == null ? "" : readOnlyReason;
    }

    /**
     * Para filtrar en el servidor (la pestaña Datos): el submenu Filtro llama a onColumnFilter y "Quitar filtro" a
     * onColumnFilterReset en vez de filtrar las filas cargadas.
     */
    public void setOnColumnFilter(ColumnFilterHandler onColumnFilter, Runnable onColumnFilterReset) {
        this.onColumnFilter = onColumnFilter;
        this.onColumnFilterReset = onColumnFilterReset;
    }

    /**
     * La tabla de los INSERT al exportar como SQL.
     */
    public void setExportTableName(String exportTableName) {
        this.exportTableName = exportTableName;
    }

    /**
     * Si la rejilla es de una tabla: lee su CREATE TABLE para "Incluir CREATE TABLE" al exportar como SQL (se llama en
     * segundo plano, desde el dialogo).
     */
    public void setCreateTableSqlLoader(Callable<String> createTableSqlLoader) {
        this.createTableSqlLoader = createTableSqlLoader;
    }

    /**
     * "Poner DEFAULT" solo donde el motor entiende DEFAULT en INSERT y UPDATE (MySQL y PostgreSQL, no SQLite).
     */
    public void setDefaultSupported(boolean isDefaultSupported) {
        this.isDefaultSupported = isDefaultSupported;
    }

    public TableView<List<String>> getTableView() {
        return resultTableView;
    }

    public int getVisibleRowCount() {
        return filteredRows.size();
    }

    /**
     * Feature 6: la rejilla pasa a editable. Las filas que lleguen tienen que ser listas mutables (se editan en sitio).
     * Doble clic, F2 o Enter editan; el menu contextual pone NULL, añade, duplica o borra filas y abre el visor.
     * readOnlyColumnIndexes: columnas que no se editan (BLOB, BIT, binarias).
     */
    public void enableEditing(TableEditSession tableEditSession, Set<Integer> readOnlyColumnIndexes, Runnable onEdited) {
        this.editSession = tableEditSession;
        this.readOnlyColumnIndexes = readOnlyColumnIndexes;
        this.onEdited = onEdited;
        tableEditSession.trackLoadedRows(sourceRows);
        resultTableView.setEditable(true);
        for (TableColumn<List<String>, ?> tableColumn : resultTableView.getColumns()) {
            int columnIndex = getDataIndex(tableColumn);
            tableColumn.setEditable(columnIndex >= 0 && !readOnlyColumnIndexes.contains(columnIndex));
        }
        resultTableView.setRowFactory(tableView -> new ResultEditableRow(this));
        resultTableView.addEventFilter(KeyEvent.KEY_PRESSED, keyEvent -> {
            if (keyEvent.getCode() == KeyCode.F2 || (keyEvent.getCode() == KeyCode.ENTER && resultTableView.getEditingCell() == null)) {
                gridEditing.editFocusedCell();
                keyEvent.consume();
            }
            else if (keyEvent.getCode() == KeyCode.DELETE && resultTableView.getEditingCell() == null) {
                deleteSelectedRows();
                keyEvent.consume();
            }
        });
    }

    public void addNewRow() {
        gridEditing.addNewRow();
    }

    public void duplicateSelectedRow() {
        gridEditing.duplicateSelectedRow();
    }

    /**
     * Las filas nuevas desaparecen; las que vienen del servidor quedan tachadas hasta guardar (Supr vuelve a marcarlas).
     */
    public void deleteSelectedRows() {
        gridEditing.deleteSelectedRows();
    }

    public void setSelectedCellsNull() {
        gridEditing.setSelectedCellsValue(null);
    }

    public void setSelectedCellsEmpty() {
        gridEditing.setSelectedCellsValue("");
    }

    public void setSelectedCellsDefault() {
        gridEditing.setSelectedCellsDefault();
    }

    /**
     * La posicion del valor en la fila. No vale TablePosition.getColumn(): cuenta solo las columnas visibles y se
     * descuadra al ocultar alguna.
     */
    int getDataIndex(TableColumn<?, ?> tableColumn) {
        if (tableColumn == null) return -1;
        Object columnIndex = tableColumn.getProperties().get(COLUMN_INDEX_KEY);
        return columnIndex instanceof Integer index ? index : -1;
    }

    void afterEdit() {
        resultTableView.refresh();
        applySearch(searchField.getText());
        onEdited.run();
    }

    List<String> getFocusedRow() {
        int focusedIndex = resultTableView.getFocusModel().getFocusedIndex();
        return focusedIndex < 0 ? null : resultTableView.getItems().get(focusedIndex);
    }

    /**
     * La celda con el foco: su columna y su valor, o null si no hay ninguna.
     */
    FocusedCell getFocusedCell() {
        TablePosition<List<String>, ?> focusedCell = resultTableView.getFocusModel().getFocusedCell();
        if (focusedCell == null || focusedCell.getRow() < 0 || focusedCell.getRow() >= resultTableView.getItems().size()) return null;
        int columnIndex = getDataIndex(focusedCell.getTableColumn());
        if (columnIndex < 0) return null;
        List<String> row = resultTableView.getItems().get(focusedCell.getRow());
        return new FocusedCell(columnNames.get(columnIndex), columnIndex < row.size() ? row.get(columnIndex) : null);
    }

    record FocusedCell(String columnName, String value) {
    }

    /**
     * El filtro por defecto, sobre las filas cargadas (columnName null = quitarlo). Compara como el orden de la
     * columna: los numeros por su valor; LIKE busca el texto en cualquier parte sin distinguir mayusculas.
     */
    private void applyColumnFilter(String columnName, String operator, String value) {
        int columnIndex = columnName == null ? -1 : columnNames.indexOf(columnName);
        columnFilterPredicate = columnIndex < 0 ? null : row -> rowMatcher.isColumnMatch(columnIndex < row.size() ? row.get(columnIndex) : null, operator, value);
        applySearch(searchField.getText());
    }

    /**
     * Sin distinguir mayusculas, en cualquier columna; "null" tambien encuentra los NULL. Se suma al filtro por
     * columna del menu, si lo hay.
     */
    void applySearch(String searchText) {
        String needle = searchText == null ? "" : searchText.trim().toLowerCase(Locale.ROOT);
        Predicate<List<String>> searchPredicate = needle.isEmpty() ? null : row -> rowMatcher.isRowContaining(row, needle);
        Predicate<List<String>> predicate = searchPredicate;
        if (columnFilterPredicate != null) predicate = searchPredicate == null ? columnFilterPredicate : searchPredicate.and(columnFilterPredicate);
        filteredRows.setPredicate(predicate);
        boolean isFiltered = predicate != null;
        rowCountLabel.setText(isFiltered ? __("{0} de {1} fila(s)", filteredRows.size(), sourceRows.size()) : __("{0} fila(s)", sourceRows.size()));
    }

    private void buildColumns(List<String> columnNames, Set<String> hiddenColumnNames) {
        resultTableView.getColumns().add(rowSelection.getRowNumberColumn());
        for (int i = 0; i < columnNames.size(); i++) {
            int columnIndex = i;
            String columnName = columnNames.get(i);
            // con texto (no un graphic): el menu de ocultar/mostrar columnas lista los textos de las columnas
            TableColumn<List<String>, String> tableColumn = new TableColumn<>(columnName);
            tableColumn.setUserData(columnName);
            tableColumn.getProperties().put(COLUMN_INDEX_KEY, columnIndex);
            tableColumn.setComparator(rowMatcher::compareCellValues);
            tableColumn.setPrefWidth(Math.min(300, Math.max(80, columnName.length() * 9 + 24)));
            tableColumn.setCellValueFactory(cellData -> new SimpleStringProperty(
                columnIndex < cellData.getValue().size() ? cellData.getValue().get(columnIndex) : null
            ));
            tableColumn.setCellFactory(column -> new ResultCell(this));
            tableColumn.setOnEditCommit(editEvent -> {
                if (editSession == null) return;
                editSession.setValue(editEvent.getRowValue(), columnIndex, editEvent.getNewValue());
                afterEdit();
            });
            tableColumn.setVisible(!hiddenColumnNames.contains(columnName));
            tableColumn.visibleProperty().addListener((observable, wasVisible, isVisible) -> onHiddenColumnsChanged.accept(getHiddenColumnNames()));
            resultTableView.getColumns().add(tableColumn);
        }
    }

    public Set<String> getHiddenColumnNames() {
        Set<String> hiddenColumnNames = new LinkedHashSet<>();
        for (TableColumn<List<String>, ?> tableColumn : resultTableView.getColumns()) {
            if (!tableColumn.isVisible() && getDataIndex(tableColumn) >= 0) hiddenColumnNames.add(String.valueOf(tableColumn.getUserData()));
        }
        return hiddenColumnNames;
    }
}
