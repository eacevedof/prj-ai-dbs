package modules.explorer.infrastructure.controllers;

import java.sql.SQLException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.ComboBoxTableCell;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.views.SqlCodeArea;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.explorer.domain.enums.ForeignKeyActionEnum;
import modules.explorer.domain.enums.TableIndexTypeEnum;
import modules.explorer.domain.entities.TableColumnEntity;
import modules.explorer.domain.entities.TableDefinitionEntity;
import modules.explorer.domain.entities.TableForeignKeyEntity;
import modules.explorer.domain.entities.TableIndexEntity;
import modules.explorer.domain.services.TableAlterSqlBuilder;
import modules.explorer.domain.services.TableCreateSqlBuilder;
import modules.explorer.application.altertable.AlterTableDto;
import modules.explorer.application.createtable.CreateTableDto;
import modules.explorer.application.getcreatetableoptions.GetCreateTableOptionsDto;
import modules.explorer.application.getcreatetableoptions.GetCreateTableOptionsResultDto;
import modules.explorer.application.gettabledefinition.GetTableDefinitionDto;
import modules.explorer.application.gettabledefinition.GetTableDefinitionResultDto;
import modules.explorer.application.altertable.AlterTableService;
import modules.explorer.application.createtable.CreateTableService;
import modules.explorer.application.getcreatetableoptions.GetCreateTableOptionsService;
import modules.explorer.application.gettabledefinition.GetTableDefinitionService;

/**
 * El "Alter Table" de SQLyog (MySQL/MariaDB) en pestañas: columnas (con la PK), indices, claves foraneas, opciones
 * avanzadas y el SQL que se va a ejecutar. Lee la tabla al abrirse, se edita en memoria y al guardar manda la tabla
 * de antes y la de ahora a AlterTableService, que solo cambia lo que cambio. Al guardar, onSaved recibe el nombre con
 * el que queda la tabla (el arbol la recarga).
 */
public final class TableEditorDialogController extends AbstractFxController {

    private static final String PATH_DIALOG = "/modules/explorer/infrastructure/views/table-editor-dialog.fxml";
    private static final List<String> ROW_FORMATS = List.of("DEFAULT", "DYNAMIC", "COMPACT", "COMPRESSED", "REDUNDANT", "FIXED");

    @FXML
    private TextField tableNameField;
    @FXML
    private Label databaseLabel;
    @FXML
    private TabPane editorTabPane;
    @FXML
    private TableView<TableEditorColumnRow> columnsTableView;
    @FXML
    private TableView<TableEditorIndexRow> indexesTableView;
    @FXML
    private TableView<TableEditorForeignKeyRow> foreignKeysTableView;
    @FXML
    private ComboBox<String> engineComboBox;
    @FXML
    private ComboBox<String> collationComboBox;
    @FXML
    private TextField commentField;
    @FXML
    private TextField autoIncrementField;
    @FXML
    private ComboBox<String> rowFormatComboBox;
    @FXML
    private Tab sqlTab;
    @FXML
    private StackPane sqlContainer;
    @FXML
    private Label statusLabel;
    @FXML
    private Button saveButton;
    @FXML
    private Button closeButton;

    private String connectionUuid = "";
    private String sessionKey = "";
    private String databaseName = "";
    private TableDefinitionEntity original;
    private boolean isNewTable;
    private String dbEngine = SqlDialect.MYSQL;
    private Consumer<String> onSaved = tableName -> { };
    private final SqlCodeArea sqlViewer = SqlCodeArea.getViewerInstance();
    private final TableEditorTableColumns tableColumns = new TableEditorTableColumns();
    private final TableEditorDefinitionBuilder definitionBuilder = new TableEditorDefinitionBuilder();

    /**
     * Abre el dialogo (no bloquea) y lee la tabla en segundo plano.
     */
    public static void open(Window owner, String connectionUuid, String sessionKey, String databaseName, String tableName, Consumer<String> onSaved) {
        LoadedDialog<TableEditorDialogController> loadedDialog = loadDialog(TableEditorDialogController.class, PATH_DIALOG, owner, __("Editar tabla {0}", tableName));
        loadedDialog.controller().setup(connectionUuid, sessionKey, databaseName, tableName, onSaved);
        loadedDialog.stage().show();
    }

    /**
     * El "Create Table" de SQLyog: el mismo editor, vacio, que al guardar crea la tabla en databaseName.
     */
    public static void openNewTable(Window owner, String connectionUuid, String sessionKey, String databaseName, Consumer<String> onSaved) {
        LoadedDialog<TableEditorDialogController> loadedDialog = loadDialog(TableEditorDialogController.class, PATH_DIALOG, owner, __("Crear tabla en {0}", databaseName));
        loadedDialog.controller().setupNewTable(connectionUuid, sessionKey, databaseName, onSaved);
        loadedDialog.stage().show();
    }

    private void setup(String connectionUuid, String sessionKey, String databaseName, String tableName, Consumer<String> onSaved) {
        loadEditor(connectionUuid, sessionKey, databaseName, onSaved);
        tableNameField.setText(tableName);
        setStatus(__("Leyendo la tabla..."));
        GetTableDefinitionDto getTableDefinitionDto = GetTableDefinitionDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", sessionKey, "databaseName", databaseName, "tableName", tableName
        ));
        Task<GetTableDefinitionResultDto> getTableDefinitionTask = new Task<>() {
            @Override
            protected GetTableDefinitionResultDto call() throws SQLException {
                return GetTableDefinitionService.getInstance().invoke(getTableDefinitionDto);
            }
        };
        getTableDefinitionTask.setOnSucceeded(event -> showDefinition(getTableDefinitionTask.getValue()));
        getTableDefinitionTask.setOnFailed(event -> setStatus(getErrorMessage(getTableDefinitionTask.getException())));
        startDaemon(getTableDefinitionTask, "table-editor-read");
    }

    /**
     * Sin tabla que leer: solo los motores y cotejamientos del servidor, y una primera columna para empezar a escribir.
     */
    private void setupNewTable(String connectionUuid, String sessionKey, String databaseName, Consumer<String> onSaved) {
        loadEditor(connectionUuid, sessionKey, databaseName, onSaved);
        isNewTable = true;
        setStatus(__("Leyendo motores y cotejamientos..."));
        GetCreateTableOptionsDto getCreateTableOptionsDto = GetCreateTableOptionsDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", sessionKey, "databaseName", databaseName
        ));
        Task<GetCreateTableOptionsResultDto> getCreateTableOptionsTask = new Task<>() {
            @Override
            protected GetCreateTableOptionsResultDto call() throws SQLException {
                return GetCreateTableOptionsService.getInstance().invoke(getCreateTableOptionsDto);
            }
        };
        getCreateTableOptionsTask.setOnSucceeded(event -> showNewTable(getCreateTableOptionsTask.getValue()));
        getCreateTableOptionsTask.setOnFailed(event -> setStatus(getErrorMessage(getCreateTableOptionsTask.getException())));
        startDaemon(getCreateTableOptionsTask, "table-editor-options");
    }

    private void loadEditor(String connectionUuid, String sessionKey, String databaseName, Consumer<String> onSaved) {
        this.connectionUuid = connectionUuid;
        this.sessionKey = sessionKey;
        this.databaseName = databaseName;
        this.onSaved = onSaved;
        databaseLabel.setText(__("en {0}", databaseName));
        tableColumns.setupColumnsTable(columnsTableView);
        tableColumns.setupIndexesTable(indexesTableView);
        tableColumns.setupForeignKeysTable(foreignKeysTableView);
        rowFormatComboBox.getItems().setAll(ROW_FORMATS);
        sqlContainer.getChildren().add(sqlViewer.getScrollPane());
        editorTabPane.getSelectionModel().selectedItemProperty().addListener((observable, oldTab, newTab) -> {
            if (newTab == sqlTab) refreshSqlPreview();
        });
        saveButton.setDisable(true);
    }

    /**
     * Fuera de MySQL se esconde lo que solo existe alli (sin signo, ceros, FULLTEXT/SPATIAL, las opciones de Avanzado
     * y, salvo en PostgreSQL, los comentarios): el SQL los daria como error.
     */
    private void showNewTable(GetCreateTableOptionsResultDto getCreateTableOptionsResultDto) {
        original = new TableDefinitionEntity("", List.of(), List.of(), List.of(), List.of(), "", "", "", "", "");
        dbEngine = getCreateTableOptionsResultDto.getDbEngine();
        engineComboBox.getItems().setAll(getCreateTableOptionsResultDto.getEngines());
        collationComboBox.getItems().setAll(getCreateTableOptionsResultDto.getCollations());
        SqlDialect sqlDialect = SqlDialect.getInstance(dbEngine);
        if (!sqlDialect.isMysql()) {
            tableColumns.unsignedTableColumn.setVisible(false);
            tableColumns.zerofillTableColumn.setVisible(false);
            tableColumns.indexTypeTableColumn.setCellFactory(ComboBoxTableCell.forTableColumn(TableIndexTypeEnum.INDEX, TableIndexTypeEnum.UNIQUE));
            engineComboBox.setDisable(true);
            collationComboBox.setDisable(true);
            autoIncrementField.setDisable(true);
            rowFormatComboBox.setDisable(true);
            commentField.setDisable(!sqlDialect.isPgsql());
        }
        columnsTableView.getItems().add(TableEditorColumnRow.ofNew());
        saveButton.setDisable(false);
        setStatus("");
        tableNameField.requestFocus();
    }

    private void showDefinition(GetTableDefinitionResultDto resultDto) {
        original = TableDefinitionEntity.fromPrimitives(resultDto.getTableDefinition());
        Set<String> primaryKeyColumns = new LinkedHashSet<>(original.primaryKeyColumns());
        for (TableColumnEntity column : original.columns()) {
            columnsTableView.getItems().add(TableEditorColumnRow.of(column, primaryKeyColumns.contains(column.getName())));
        }
        for (TableIndexEntity index : original.indexes()) indexesTableView.getItems().add(TableEditorIndexRow.of(index));
        for (TableForeignKeyEntity foreignKey : original.foreignKeys()) foreignKeysTableView.getItems().add(TableEditorForeignKeyRow.of(foreignKey));
        engineComboBox.getItems().setAll(resultDto.getEngines());
        engineComboBox.setValue(original.engine());
        collationComboBox.getItems().setAll(resultDto.getCollations());
        collationComboBox.setValue(original.collation());
        commentField.setText(original.comment());
        autoIncrementField.setText(original.autoIncrement());
        rowFormatComboBox.setValue(original.rowFormat());
        saveButton.setDisable(false);
        setStatus("");
    }

    @FXML
    private void onAddColumn() {
        columnsTableView.getItems().add(TableEditorColumnRow.ofNew());
        editLastName(columnsTableView);
    }

    @FXML
    private void onInsertColumn() {
        int selectedIndex = Math.max(0, columnsTableView.getSelectionModel().getSelectedIndex());
        columnsTableView.getItems().add(selectedIndex, TableEditorColumnRow.ofNew());
        columnsTableView.getSelectionModel().select(selectedIndex);
        columnsTableView.edit(selectedIndex, columnsTableView.getColumns().getFirst());
    }

    @FXML
    private void onDeleteColumn() {
        TableEditorColumnRow columnRow = columnsTableView.getSelectionModel().getSelectedItem();
        if (columnRow == null) return;
        if (!columnRow.originalName.isEmpty() && !isDeleteConfirmed(__("¿Borrar la columna {0}? Se pierden sus datos al guardar.", columnRow.originalName))) return;
        columnsTableView.getItems().remove(columnRow);
    }

    @FXML
    private void onMoveColumnUp() {
        moveSelectedColumn(-1);
    }

    @FXML
    private void onMoveColumnDown() {
        moveSelectedColumn(1);
    }

    private void moveSelectedColumn(int offset) {
        int selectedIndex = columnsTableView.getSelectionModel().getSelectedIndex();
        int targetIndex = selectedIndex + offset;
        if (selectedIndex < 0 || targetIndex < 0 || targetIndex >= columnsTableView.getItems().size()) return;
        TableEditorColumnRow columnRow = columnsTableView.getItems().remove(selectedIndex);
        columnsTableView.getItems().add(targetIndex, columnRow);
        columnsTableView.getSelectionModel().select(targetIndex);
    }

    @FXML
    private void onAddIndex() {
        indexesTableView.getItems().add(new TableEditorIndexRow("", "ix_" + tableNameField.getText().trim(), TableIndexTypeEnum.INDEX, ""));
        editLastName(indexesTableView);
    }

    @FXML
    private void onDeleteIndex() {
        TableEditorIndexRow indexRow = indexesTableView.getSelectionModel().getSelectedItem();
        if (indexRow != null) indexesTableView.getItems().remove(indexRow);
    }

    @FXML
    private void onAddForeignKey() {
        foreignKeysTableView.getItems().add(new TableEditorForeignKeyRow("", "fk_" + tableNameField.getText().trim(), "", "", "", ForeignKeyActionEnum.RESTRICT, ForeignKeyActionEnum.RESTRICT));
        editLastName(foreignKeysTableView);
    }

    @FXML
    private void onDeleteForeignKey() {
        TableEditorForeignKeyRow foreignKeyRow = foreignKeysTableView.getSelectionModel().getSelectedItem();
        if (foreignKeyRow != null) foreignKeysTableView.getItems().remove(foreignKeyRow);
    }

    @FXML
    private void onSave() {
        if (original == null) return;
        saveTable(false);
    }

    private void saveTable(boolean isConfirmed) {
        Task<String> saveTableTask = isNewTable ? getCreateTableTask(isConfirmed) : getAlterTableTask(isConfirmed);
        saveButton.setDisable(true);
        setStatus(__("Guardando..."));
        saveTableTask.setOnSucceeded(event -> {
            onSaved.accept(saveTableTask.getValue());
            ((Stage) closeButton.getScene().getWindow()).close();
        });
        saveTableTask.setOnFailed(event -> {
            saveButton.setDisable(false);
            Throwable throwable = saveTableTask.getException();
            if (isPreconditionRequired(throwable)) {
                setStatus("");
                if (isConfirmed(throwable.getMessage() + ".\n\n" + __("¿Guardar igualmente?"))) saveTable(true);
                return;
            }
            setStatus(getErrorMessage(throwable));
            showError(throwable);
        });
        startDaemon(saveTableTask, "table-editor-save");
    }

    private Task<String> getCreateTableTask(boolean isConfirmed) {
        CreateTableDto createTableDto = CreateTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", sessionKey, "databaseName", databaseName,
            "edited", getEditedDefinition().toPrimitives(), "isConfirmed", isConfirmed
        ));
        return new Task<>() {
            @Override
            protected String call() throws SQLException {
                return CreateTableService.getInstance().invoke(createTableDto).getTableName();
            }
        };
    }

    private Task<String> getAlterTableTask(boolean isConfirmed) {
        AlterTableDto alterTableDto = AlterTableDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid, "sessionKey", sessionKey, "databaseName", databaseName,
            "original", original.toPrimitives(), "edited", getEditedDefinition().toPrimitives(), "isConfirmed", isConfirmed
        ));
        return new Task<>() {
            @Override
            protected String call() throws SQLException {
                return AlterTableService.getInstance().invoke(alterTableDto).getTableName();
            }
        };
    }

    @FXML
    private void onClose() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }

    /**
     * La pestaña SQL: los errores que impedirian guardar o las sentencias que se van a ejecutar.
     */
    private void refreshSqlPreview() {
        if (original == null) return;
        TableDefinitionEntity edited = getEditedDefinition();
        TableAlterSqlBuilder tableAlterSqlBuilder = TableAlterSqlBuilder.getInstance();
        TableCreateSqlBuilder tableCreateSqlBuilder = TableCreateSqlBuilder.getInstance(dbEngine);
        List<String> errors = isNewTable ? tableCreateSqlBuilder.getErrors(edited) : tableAlterSqlBuilder.getErrors(edited);
        if (!errors.isEmpty()) {
            sqlViewer.setSql("-- " + __("No se puede guardar:") + "\n-- " + String.join("\n-- ", errors));
            return;
        }
        List<String> statements = isNewTable
            ? tableCreateSqlBuilder.getStatements(databaseName, edited)
            : tableAlterSqlBuilder.getStatements(databaseName, original, edited);
        sqlViewer.setSql(statements.isEmpty() ? "-- " + __("Sin cambios") : String.join(";\n\n", statements) + ";");
    }

    /**
     * La tabla tal como esta en el dialogo (TableEditorDefinitionBuilder).
     */
    private TableDefinitionEntity getEditedDefinition() {
        return definitionBuilder.getEditedDefinition(
            original,
            columnsTableView.getItems(),
            indexesTableView.getItems(),
            foreignKeysTableView.getItems(),
            new TableEditorDefinitionBuilder.TableOptions(
                tableNameField.getText().trim(),
                getComboText(engineComboBox),
                getComboText(collationComboBox),
                commentField.getText(),
                autoIncrementField.getText().trim(),
                getComboText(rowFormatComboBox)
            )
        );
    }

    private String getComboText(ComboBox<String> comboBox) {
        String text = comboBox.isEditable() ? comboBox.getEditor().getText() : comboBox.getValue();
        return text == null ? "" : text.trim();
    }

    private <S> void editLastName(TableView<S> tableView) {
        int lastIndex = tableView.getItems().size() - 1;
        tableView.getSelectionModel().select(lastIndex);
        tableView.scrollTo(lastIndex);
        tableView.edit(lastIndex, tableView.getColumns().getFirst());
    }

    private void setStatus(String status) {
        statusLabel.setText(status);
    }
}
