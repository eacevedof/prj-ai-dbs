package modules.query.infrastructure.controllers;

import java.sql.SQLException;
import java.util.function.Consumer;
import java.util.function.Supplier;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.StackPane;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.views.SqlCodeArea;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getInt;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.query.domain.entities.SqlStatementEntity;
import modules.query.domain.services.SqlStatementSplitter;
import modules.query.application.cancelquery.CancelQueryDto;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryResultDto;
import modules.query.application.cancelquery.CancelQueryService;
import modules.query.application.executequery.ExecuteQueryService;
import modules.query.infrastructure.views.CompletionPopup;

/**
 * Una pestaña de query: editor con resaltado, ejecutar la sentencia actual (F9, Ctrl+Enter) o todas (Ctrl+F9) en
 * segundo plano con Cancelar, y el resultado en rejillas (una por result set), en texto plano y en Mensajes.
 * La pestaña de conexion le da su sesion, la BD activa y que hacer con Ctrl+T / Ctrl+W.
 */
public final class QueryTabController extends AbstractFxController {

    private static final int DEFAULT_MAX_ROWS = 1000;

    @FXML
    private Button executeButton;
    @FXML
    private Button executeAllButton;
    @FXML
    private Button cancelButton;
    @FXML
    private TextField maxRowsField;
    @FXML
    private StackPane editorContainer;
    @FXML
    private QueryHistoryController queryHistoryController;

    // lo leen sus partes (mismo paquete)
    @FXML
    Label statusLabel;
    @FXML
    TabPane resultTabPane;
    @FXML
    Tab textTab;
    @FXML
    Tab messagesTab;
    @FXML
    Tab historyTab;
    @FXML
    TextArea resultTextArea;
    @FXML
    TextArea messagesTextArea;
    String connectionUuid = "";
    String dbEngine = SqlDialect.MYSQL;
    String sessionKey = "";
    Supplier<String> activeDatabaseSupplier = () -> "";
    Consumer<String> onActiveDatabaseChanged = databaseName -> { };
    // tras guardar los cambios de la rejilla se vuelve a ejecutar el SELECT: esto se ensena al acabar
    String statusAfterReload = "";

    private final SqlCodeArea sqlCodeArea = SqlCodeArea.getEditorInstance();
    private final QueryResultsController queryResults = new QueryResultsController(this);
    private Runnable onNewTab = () -> { };
    private Runnable onCloseTab = () -> { };
    private String openedSql = "";
    private boolean isRunning;
    private SchemaCacheController schemaCache;

    @FXML
    private void initialize() {
        sqlCodeArea.addEventFilter(KeyEvent.KEY_PRESSED, this::onEditorKeyPressed);
        new QueryEditorGestures(sqlCodeArea).install();
        editorContainer.getChildren().add(sqlCodeArea.getScrollPane());
        CompletionPopup.getInstance(sqlCodeArea, () -> schemaCache, () -> activeDatabaseSupplier.get(), () -> dbEngine).install();
        historyTab.selectedProperty().addListener((observable, wasSelected, isSelected) -> {
            if (isSelected) queryHistoryController.refresh();
        });
    }

    /**
     * Lo llama la pestaña de conexion justo despues de cargar el .fxml.
     */
    public void setup(
        String connectionUuid,
        String sessionKey,
        Supplier<String> activeDatabaseSupplier,
        Consumer<String> onActiveDatabaseChanged,
        Runnable onNewTab,
        Runnable onCloseTab
    ) {
        this.connectionUuid = connectionUuid;
        this.sessionKey = sessionKey;
        this.activeDatabaseSupplier = activeDatabaseSupplier;
        this.onActiveDatabaseChanged = onActiveDatabaseChanged;
        this.dbEngine = TargetSessionFactory.getInstance().getDbEngine(connectionUuid);
        this.onNewTab = onNewTab;
        this.onCloseTab = onCloseTab;
        queryHistoryController.setup(connectionUuid, dbEngine, this::pasteFromHistory);
    }

    /**
     * La cache de esquema de la conexion para el autocompletado (una por pestaña de conexion, compartida).
     */
    public void setSchemaCache(SchemaCacheController schemaCache) {
        this.schemaCache = schemaCache;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public boolean isRunning() {
        return isRunning;
    }

    public void focusEditor() {
        sqlCodeArea.requestFocus();
    }

    public void insertText(String text) {
        sqlCodeArea.replaceSelection(text);
        sqlCodeArea.requestFocus();
    }

    /**
     * Desde el arbol (SELECT de una tabla, SHOW CREATE de un objeto): pone el SQL y lo ejecuta.
     */
    public void setSqlAndExecute(String sql) {
        sqlCodeArea.replaceText(sql);
        sqlCodeArea.moveTo(0);
        execute(sql);
    }

    public String getSql() {
        return sqlCodeArea.getText();
    }

    /**
     * Al recuperar una pestaña guardada: su SQL, sin ejecutarlo y sin que cuente como algo que deshacer.
     */
    public void setSql(String sql) {
        sqlCodeArea.replaceText(sql);
        openedSql = sql;
        sqlCodeArea.moveTo(0);
        sqlCodeArea.getUndoManager().forgetHistory();
    }

    /**
     * Si el SQL ya no es el que tenia al abrirse (vacio en una nueva, el recuperado en una guardada): "Cerrar las no
     * modificadas" deja las que si.
     */
    public boolean isModified() {
        return !getSql().equals(openedSql);
    }

    /**
     * Cada cambio del SQL (para guardar las pestañas, con retardo, quien la crea).
     */
    public void setOnSqlChanged(Runnable onSqlChanged) {
        sqlCodeArea.textProperty().addListener((observable, oldSql, newSql) -> onSqlChanged.run());
    }

    @FXML
    private void onExecuteCurrent() {
        String selectedText = sqlCodeArea.getSelectedText();
        if (!selectedText.isBlank()) {
            execute(selectedText);
            return;
        }
        SqlStatementEntity statementAtCaret = SqlStatementSplitter.getInstance(dbEngine)
            .getStatementAt(sqlCodeArea.getText(), sqlCodeArea.getCaretPosition());
        if (statementAtCaret == null) return;
        sqlCodeArea.selectRange(statementAtCaret.getStartIndex(), statementAtCaret.getStartIndex() + statementAtCaret.getSql().length());
        execute(statementAtCaret.getSql());
    }

    @FXML
    private void onExecuteAll() {
        execute(sqlCodeArea.getText());
    }

    /**
     * Feature 8: el historial es una pestaña del resultado (como History en SQLyog): Ctrl+H o el boton la ensenan.
     */
    @FXML
    private void onShowHistory() {
        if (historyTab.isSelected()) queryHistoryController.refresh();
        resultTabPane.getSelectionModel().select(historyTab);
        queryHistoryController.focusSearch();
    }

    /**
     * Vacia el editor de la pestaña. Pasa por el undo: Ctrl+Z lo recupera.
     */
    @FXML
    private void onClearEditor() {
        sqlCodeArea.replaceText("");
        sqlCodeArea.requestFocus();
    }

    /**
     * El SQL elegido en el historial se inserta donde esta el cursor (en un editor vacio, lo sustituye).
     */
    private void pasteFromHistory(String sql) {
        if (sqlCodeArea.getText().isBlank()) {
            sqlCodeArea.replaceText(sql);
            return;
        }
        insertText(sql);
    }

    @FXML
    private void onCancel() {
        cancel();
    }

    /**
     * Corta lo que este en marcha (tambien al cerrar la pestaña). No hace nada si no hay nada ejecutandose.
     */
    public void cancel() {
        if (!isRunning) return;
        try {
            CancelQueryService.getInstance().invoke(CancelQueryDto.fromPrimitives(Primitives.of("sessionKey", sessionKey)));
            statusLabel.setText(__("Cancelando..."));
        }
        catch (SQLException | RuntimeException e) {
            showError(e);
        }
    }

    private void onEditorKeyPressed(KeyEvent keyEvent) {
        boolean isCtrl = keyEvent.isShortcutDown();
        KeyCode keyCode = keyEvent.getCode();
        if (keyCode == KeyCode.F9 && isCtrl) {
            onExecuteAll();
        }
        else if (keyCode == KeyCode.F9 || (keyCode == KeyCode.ENTER && isCtrl)) {
            onExecuteCurrent();
        }
        else if (keyCode == KeyCode.H && isCtrl) {
            onShowHistory();
        }
        else if (keyCode == KeyCode.T && isCtrl) {
            onNewTab.run();
        }
        else if (keyCode == KeyCode.W && isCtrl) {
            onCloseTab.run();
        }
        else {
            return;
        }
        keyEvent.consume();
    }

    /**
     * Ejecutar de nuevo sustituye las rejillas: si alguna tiene cambios sin guardar, se pregunta antes.
     */
    private void execute(String sql) {
        if (isRunning || sql.isBlank()) return;
        int changeCount = getPendingChangeCount();
        if (changeCount > 0 && !isConfirmed(__("El resultado tiene {0} cambio(s) sin guardar. ¿Descartarlos y ejecutar?", changeCount))) {
            return;
        }
        statusAfterReload = "";
        execute(sql, false);
    }

    /**
     * Los cambios sin guardar de las rejillas editables del resultado (SELECT de una sola tabla).
     */
    public boolean hasPendingChanges() {
        return getPendingChangeCount() > 0;
    }

    private int getPendingChangeCount() {
        return queryResults.getEditableResultControllers().stream().mapToInt(EditableResultController::getChangeCount).sum();
    }

    /**
     * Despues de guardar o cancelar los cambios de una rejilla: vuelve a lanzar su SELECT, sin preguntar.
     */
    void reload(String sql, String statusMessage) {
        if (isRunning) return;
        statusAfterReload = statusMessage;
        execute(sql, false);
    }

    /**
     * isConfirmed: el usuario ya acepto las sentencias destructivas de una conexion de produccion (feature 44).
     */
    private void execute(String sql, boolean isConfirmed) {
        if (isRunning || sql.isBlank()) return;

        ExecuteQueryDto executeQueryDto = ExecuteQueryDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", sessionKey,
            "databaseName", activeDatabaseSupplier.get(),
            "sqlQuery", sql,
            "maxRows", getMaxRows(),
            "isConfirmed", isConfirmed
        ));
        Task<ExecuteQueryResultDto> executeQueryTask = new Task<>() {
            @Override
            protected ExecuteQueryResultDto call() {
                return ExecuteQueryService.getInstance().invoke(executeQueryDto);
            }
        };
        executeQueryTask.setOnSucceeded(event -> {
            setRunning(false);
            queryResults.showResults(executeQueryTask.getValue());
        });
        executeQueryTask.setOnFailed(event -> {
            setRunning(false);
            Throwable exception = executeQueryTask.getException();
            if (isPreconditionRequired(exception)) {
                if (isProductionConfirmed(__("Sentencias destructivas en PRODUCCIÓN"), exception.getMessage())) {
                    execute(sql, true);
                    return;
                }
                statusLabel.setText(__("No ejecutado"));
                return;
            }
            queryResults.clearGridTabs();
            resultTextArea.clear();
            messagesTextArea.setText(getErrorMessage(executeQueryTask.getException()));
            resultTabPane.getSelectionModel().select(messagesTab);
            statusLabel.setText(__("Error"));
        });

        setRunning(true);
        statusLabel.setText(__("Ejecutando..."));
        startDaemon(executeQueryTask, "execute-query");
    }

    private int getMaxRows() {
        String maxRowsText = maxRowsField.getText().trim();
        int maxRows = getInt(maxRowsText);
        if (maxRowsText.isEmpty() || maxRows < 0) {
            maxRowsField.setText(String.valueOf(DEFAULT_MAX_ROWS));
            return DEFAULT_MAX_ROWS;
        }
        return maxRows;
    }

    private void setRunning(boolean isRunning) {
        this.isRunning = isRunning;
        executeButton.setDisable(isRunning);
        executeAllButton.setDisable(isRunning);
        cancelButton.setDisable(!isRunning);
    }
}
