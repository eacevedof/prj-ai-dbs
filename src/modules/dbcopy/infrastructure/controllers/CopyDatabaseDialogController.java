package modules.dbcopy.infrastructure.controllers;

import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.CheckBoxTreeItem;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.RadioButton;
import javafx.scene.control.TreeView;
import javafx.scene.control.cell.CheckBoxTreeCell;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import modules.shared.infrastructure.components.uuid.UuidGenerator;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.controllers.MissingSqliteFileController;

import modules.dbcopy.domain.enums.DbCopyConfigEnum;
import modules.dbcopy.domain.services.DatabaseCopyNameBuilder;
import modules.dbcopy.application.copydatabase.CopyDatabaseDto;
import modules.dbcopy.application.copydatabase.CopyDatabaseResultDto;
import modules.dbcopy.application.listcopyobjects.ListCopyObjectsDto;
import modules.dbcopy.application.listcopyobjects.ListCopyObjectsResultDto;
import modules.dbcopy.application.listcopytargetdatabases.ListCopyTargetDatabasesDto;
import modules.dbcopy.application.listcopytargetdatabases.ListCopyTargetDatabasesResultDto;
import modules.dbcopy.application.listcopytargets.ListCopyTargetsDto;
import modules.dbcopy.application.listcopytargets.ListCopyTargetsResultDto;
import modules.dbcopy.application.copydatabase.CopyDatabaseService;
import modules.dbcopy.application.listcopyobjects.ListCopyObjectsService;
import modules.dbcopy.application.listcopytargetdatabases.ListCopyTargetDatabasesService;
import modules.dbcopy.application.listcopytargets.ListCopyTargetsService;
import modules.dbcopy.infrastructure.components.DbCopyProgressTracker;

/**
 * Feature 29: el dialogo "Copiar BD" de SQLyog. A la izquierda los objetos de la BD origen con casillas (todo
 * marcado, o solo la tabla desde la que se abrio); a la derecha la conexion y la BD destino y las opciones. La copia
 * corre en segundo plano con barra de progreso y se puede parar; al acabar, el resumen por objeto.
 */
public final class CopyDatabaseDialogController extends AbstractFxController {

    private static final String PATH_DIALOG = "/modules/dbcopy/infrastructure/views/copy-database-dialog.fxml";
    private static final String COPY_ID_PREFIX = "dbcopy-run-";
    private static final String STYLE_STATUS_ERROR = SharedStyleEnum.FORM_MESSAGE_ERROR;
    private static final String STYLE_STATUS_OK = "form-message-ok";

    @FXML
    private Label sourceNameLabel;
    @FXML
    private TreeView<String> objectsTreeView;
    @FXML
    private ComboBox<Map<String, Object>> targetConnectionComboBox;
    @FXML
    private Label engineHintLabel;
    @FXML
    private ComboBox<String> targetDatabaseComboBox;
    @FXML
    private RadioButton structureOnlyRadio;
    @FXML
    private CheckBox dropIfExistsCheckBox;
    @FXML
    private CheckBox bulkInsertCheckBox;
    @FXML
    private CheckBox ignoreDefinerCheckBox;
    @FXML
    private CheckBox copyTriggersCheckBox;
    @FXML
    private ProgressBar progressBar;
    @FXML
    private Label statusLabel;
    @FXML
    private Button summaryButton;
    @FXML
    private Button copyButton;
    @FXML
    private Button closeButton;

    private final CopyObjectsTree copyObjectsTree = new CopyObjectsTree();
    private final CopyDatabaseSummaryView copyDatabaseSummaryView = new CopyDatabaseSummaryView();
    private String dialogSessionPrefix = "";
    private String sourceConnectionUuid = "";
    private String sourceDatabase = "";
    private String sourceEngine = DbEngineEnum.MYSQL;
    // las tablas que llegan marcadas; vacio = se copia la BD entera
    private List<String> preselectedTables = List.of();
    private volatile boolean isCancelRequested;
    private boolean isRunning;
    private CopyDatabaseResultDto copyDatabaseResultDto;
    // "" = otra conexion por defecto (lo normal es copiar entre servidores); al duplicar, la misma
    private String preferredTargetConnectionUuid = "";
    private Runnable onCopied = () -> { };
    // null = sin filtro (Duplicar BD va a la misma conexion)
    private Set<String> openConnectionUuids = null;
    private Stage dialogStage;

    /**
     * Abre el dialogo (no bloquea). preselectedTables vacio = toda la BD marcada; si no, solo esas tablas.
     */
    public static void open(Window owner, String sourceConnectionUuid, String sourceDatabase, List<String> preselectedTables, Set<String> openConnectionUuids) {
        CopyDatabaseDialogController copyDatabaseDialogController = getLoadedController(owner, getTitle(preselectedTables.size()));
        copyDatabaseDialogController.openConnectionUuids = openConnectionUuids;
        copyDatabaseDialogController.setup(sourceConnectionUuid, sourceDatabase, preselectedTables, sourceDatabase);
        copyDatabaseDialogController.dialogStage.show();
    }

    private static String getTitle(int preselectedTablesCount) {
        return switch (preselectedTablesCount) {
            case 0 -> __("Copiar BD a otro servidor/BD");
            case 1 -> __("Copiar tabla a otro servidor/BD");
            default -> __("Copiar tablas a otro servidor/BD");
        };
    }

    /**
     * "Duplicar BD": el mismo dialogo con el destino ya puesto, la misma conexion y &lt;bd&gt;_copy_&lt;ymdhis&gt;
     * (se crea). onDuplicated corre al acabar la copia, para recargar el arbol.
     */
    public static void openDuplicate(Window owner, String sourceConnectionUuid, String sourceDatabase, Runnable onDuplicated) {
        CopyDatabaseDialogController copyDatabaseDialogController = getLoadedController(owner, __("Duplicar BD"));
        copyDatabaseDialogController.preferredTargetConnectionUuid = sourceConnectionUuid;
        copyDatabaseDialogController.onCopied = onDuplicated;
        String copyDatabaseName = DatabaseCopyNameBuilder.getInstance().getCopyDatabaseName(sourceDatabase, DateTimer.getInstance().getNowDt());
        copyDatabaseDialogController.setup(sourceConnectionUuid, sourceDatabase, List.of(), copyDatabaseName);
        copyDatabaseDialogController.dialogStage.show();
    }

    private static CopyDatabaseDialogController getLoadedController(Window owner, String title) {
        LoadedDialog<CopyDatabaseDialogController> loadedDialog = loadDialog(CopyDatabaseDialogController.class, PATH_DIALOG, owner, title);
        CopyDatabaseDialogController copyDatabaseDialogController = loadedDialog.controller();
        Stage dialogStage = loadedDialog.stage();
        dialogStage.setOnCloseRequest(event -> {
            if (copyDatabaseDialogController.isRunning) {
                copyDatabaseDialogController.isCancelRequested = true;
                event.consume();
                return;
            }
            copyDatabaseDialogController.closeSessions();
        });
        copyDatabaseDialogController.dialogStage = dialogStage;
        return copyDatabaseDialogController;
    }

    /**
     * targetDatabase: el nombre que aparece escrito en la BD destino (una nueva se escribe a mano).
     */
    private void setup(String sourceConnectionUuid, String sourceDatabase, List<String> preselectedTables, String targetDatabase) {
        this.sourceConnectionUuid = sourceConnectionUuid;
        this.sourceDatabase = sourceDatabase;
        this.preselectedTables = List.copyOf(preselectedTables);
        this.sourceEngine = TargetSessionFactory.getInstance().getDbEngine(sourceConnectionUuid);
        this.dialogSessionPrefix = UuidGenerator.getInstance().getUniqueIdWithPrefix(DbCopyConfigEnum.COPY_DIALOG_SESSION_PREFIX);
        objectsTreeView.setCellFactory(CheckBoxTreeCell.forTreeView());
        objectsTreeView.setRoot(new CheckBoxTreeItem<>(""));
        targetConnectionComboBox.setCellFactory(listView -> new CopyTargetConnectionCell());
        targetConnectionComboBox.setButtonCell(new CopyTargetConnectionCell());
        targetConnectionComboBox.valueProperty().addListener((observable, oldValue, newValue) -> {
            applyEngineMode();
            loadTargetDatabases(newValue);
        });
        targetDatabaseComboBox.getEditor().setText(targetDatabase);

        loadConnections();
        loadSourceObjects();
    }

    private void loadConnections() {
        ListCopyTargetsResultDto listCopyTargetsResultDto = ListCopyTargetsService.getInstance().invoke(ListCopyTargetsDto.fromPrimitives(Primitives.of(
            "sourceConnectionUuid", sourceConnectionUuid,
            "preferredTargetConnectionUuid", preferredTargetConnectionUuid,
            "openConnectionUuids", openConnectionUuids == null ? null : List.copyOf(openConnectionUuids)
        )));
        String sourceConnectionName = listCopyTargetsResultDto.getSourceConnectionName();
        if (!sourceConnectionName.isEmpty()) sourceNameLabel.setText(sourceConnectionName + " - " + sourceDatabase);
        targetConnectionComboBox.getItems().setAll(listCopyTargetsResultDto.getTargetConnections());
        String defaultTargetConnectionUuid = listCopyTargetsResultDto.getDefaultTargetConnectionUuid();
        for (Map<String, Object> connection : targetConnectionComboBox.getItems()) {
            if (!getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID)).equals(defaultTargetConnectionUuid)) continue;
            targetConnectionComboBox.getSelectionModel().select(connection);
            break;
        }
    }

    private void loadSourceObjects() {
        setStatus(__("Leyendo los objetos de {0}...", sourceDatabase));
        ListCopyObjectsDto listCopyObjectsDto = ListCopyObjectsDto.fromPrimitives(Primitives.of(
            "connectionUuid", sourceConnectionUuid,
            "sessionKey", dialogSessionPrefix + SessionKeyEnum.SEPARATOR + SessionKeyEnum.SOURCE,
            "databaseName", sourceDatabase
        ));
        runInBackground(
            () -> ListCopyObjectsService.getInstance().invoke(listCopyObjectsDto),
            listCopyObjectsResultDto -> {
                showSourceObjects(listCopyObjectsResultDto);
                setStatus("");
            },
            throwable -> setStatus(getErrorMessage(throwable)),
            "dbcopy-list-objects"
        );
    }

    private void showSourceObjects(ListCopyObjectsResultDto listCopyObjectsResultDto) {
        copyObjectsTree.showSourceObjects(objectsTreeView, listCopyObjectsResultDto, preselectedTables);
        // al copiar tablas sueltas se copian tambien sus triggers: la casilla sale marcada
        if (!preselectedTables.isEmpty()) copyTriggersCheckBox.setSelected(true);
        applyEngineMode();
    }

    /**
     * MySQL a MySQL copia todo; entre motores (o entre dos que no son MySQL) solo tablas: lo demas se desmarca y las
     * opciones de MySQL (DEFINER, triggers asociados) no aplican.
     */
    private void applyEngineMode() {
        boolean isBetweenEngines = isBetweenEngines();
        engineHintLabel.setVisible(isBetweenEngines);
        engineHintLabel.setManaged(isBetweenEngines);
        ignoreDefinerCheckBox.setDisable(isRunning || isBetweenEngines);
        copyTriggersCheckBox.setDisable(isRunning || isBetweenEngines);
        if (!isBetweenEngines) return;
        copyObjectsTree.uncheckAllButTables();
    }

    private boolean isBetweenEngines() {
        Map<String, Object> targetConnection = targetConnectionComboBox.getValue();
        String targetEngine = targetConnection == null ? DbEngineEnum.MYSQL : getTrimmedString(targetConnection.get(ConnectionsKeyEnum.DB_ENGINE));
        return !DbEngineEnum.MYSQL.equals(sourceEngine) || !DbEngineEnum.MYSQL.equals(targetEngine);
    }

    private void loadTargetDatabases(Map<String, Object> targetConnection) {
        if (targetConnection == null) return;
        String typedDatabase = targetDatabaseComboBox.getEditor().getText();
        String connectionUuid = getTrimmedString(targetConnection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        ListCopyTargetDatabasesDto listCopyTargetDatabasesDto = ListCopyTargetDatabasesDto.fromPrimitives(Primitives.of(
            "sourceConnectionUuid", sourceConnectionUuid,
            "sourceDatabase", sourceDatabase,
            "targetConnectionUuid", connectionUuid,
            "sessionKey", dialogSessionPrefix + SessionKeyEnum.SEPARATOR + SessionKeyEnum.TARGET_PREFIX + connectionUuid,
            "typedDatabase", typedDatabase
        ));
        targetDatabaseComboBox.getItems().clear();
        setStatus(__("Leyendo las BD del destino..."));
        runInBackground(
            () -> ListCopyTargetDatabasesService.getInstance().invoke(listCopyTargetDatabasesDto),
            listCopyTargetDatabasesResultDto -> {
                if (!connectionUuid.equals(getTargetConnectionUuid())) return;
                targetDatabaseComboBox.getItems().setAll(listCopyTargetDatabasesResultDto.getDatabaseNames());
                targetDatabaseComboBox.getEditor().setText(listCopyTargetDatabasesResultDto.getTargetDatabase());
                setStatus(getNewTargetDatabaseStatus(listCopyTargetDatabasesResultDto));
            },
            throwable -> {
                // SQLite local con un fichero que no existe: se ofrece crearlo vacio y se vuelven a leer sus BD
                if (MissingSqliteFileController.getInstance().isFileCreated(throwable)) {
                    loadTargetDatabases(targetConnection);
                    return;
                }
                setStatus(getErrorMessage(throwable));
            },
            "dbcopy-list-target-databases"
        );
    }

    /**
     * Vacio si la BD destino ya existe (o no hay nombre); si no, que se creara: en SQLite local, como fichero
     * &lt;bd&gt;.sqlite junto al de la conexion.
     */
    private String getNewTargetDatabaseStatus(ListCopyTargetDatabasesResultDto listCopyTargetDatabasesResultDto) {
        if (!listCopyTargetDatabasesResultDto.isNewTargetDatabase()) return "";
        String targetDatabase = listCopyTargetDatabasesResultDto.getTargetDatabase();
        if (listCopyTargetDatabasesResultDto.isSqliteTarget()) return __("La BD {0} no existe en el destino: se creará el fichero {0}.sqlite junto al de la conexión.", targetDatabase);
        return __("La BD {0} no existe en el destino: se creará.", targetDatabase);
    }

    @FXML
    private void onCopy() {
        if (isRunning) {
            isCancelRequested = true;
            copyButton.setDisable(true);
            setStatus(__("Parando en cuanto acabe la página en curso..."));
            return;
        }
        runCopy(false);
    }

    /**
     * La copia corre en segundo plano; su progreso y el Parar llegan por DbCopyProgressTracker con un id de copia propio.
     */
    private void runCopy(boolean isConfirmed) {
        String copyId = UuidGenerator.getInstance().getUniqueIdWithPrefix(COPY_ID_PREFIX);
        CopyDatabaseDto copyDatabaseDto = CopyDatabaseDto.fromPrimitives(Primitives.of(
            "copyId", copyId,
            "sourceConnectionUuid", sourceConnectionUuid,
            "sourceDatabase", sourceDatabase,
            "targetConnectionUuid", getTargetConnectionUuid(),
            "targetDatabase", targetDatabaseComboBox.getEditor().getText(),
            "objects", copyObjectsTree.getCheckedObjects(isBetweenEngines()),
            "isStructureOnly", structureOnlyRadio.isSelected(),
            "isDropIfExists", dropIfExistsCheckBox.isSelected(),
            "isBulkInsert", bulkInsertCheckBox.isSelected(),
            "isIgnoreDefiner", ignoreDefinerCheckBox.isSelected(),
            "isCopyAssociatedTriggers", copyTriggersCheckBox.isSelected(),
            "isConfirmed", isConfirmed
        ));
        setRunning(true);
        progressBar.setProgress(0);
        setStatus(__("Copiando..."));
        DbCopyProgressTracker dbCopyProgressTracker = DbCopyProgressTracker.getInstance();
        dbCopyProgressTracker.register(copyId, new CopyDatabaseProgressListener(progressBar, this::setStatus, () -> isCancelRequested));
        runInBackground(
            () -> CopyDatabaseService.getInstance().invoke(copyDatabaseDto),
            copyDatabaseResultDto -> {
                dbCopyProgressTracker.unregister(copyId);
                showResult(copyDatabaseResultDto);
            },
            throwable -> {
                dbCopyProgressTracker.unregister(copyId);
                setRunning(false);
                if (isPreconditionRequired(throwable)) {
                    setStatus("");
                    if (isConfirmed(throwable.getMessage() + ".\n\n" + __("¿Copiar igualmente?"))) runCopy(true);
                    return;
                }
                setErrorStatus(getErrorMessage(throwable));
            },
            "dbcopy-copy"
        );
    }

    private void showResult(CopyDatabaseResultDto copyDatabaseResultDto) {
        setRunning(false);
        this.copyDatabaseResultDto = copyDatabaseResultDto;
        summaryButton.setDisable(false);
        progressBar.setProgress(copyDatabaseResultDto.isCancelled() ? progressBar.getProgress() : 1);
        String status = (copyDatabaseResultDto.isCancelled() ? __("Parada.") : __("Hecho.")) + " "
            + __("{0} objetos copiados", copyDatabaseResultDto.getOkCount()) + ", " + __("{0} filas", String.format("%,d", copyDatabaseResultDto.getCopiedRows()))
            + (copyDatabaseResultDto.getErrorCount() > 0 ? ", " + __("{0} con error", copyDatabaseResultDto.getErrorCount()) : "")
            + " " + __("en {0} s.", String.format("%.1f", copyDatabaseResultDto.getElapsedMs() / 1000.0));
        if (copyDatabaseResultDto.getErrorCount() > 0) {
            setErrorStatus(status + "\n" + copyDatabaseSummaryView.getFirstError(copyDatabaseResultDto));
            onCopied.run();
            onShowSummary();
            return;
        }
        if (copyDatabaseResultDto.isCancelled()) setStatus(status);
        else setOkStatus(status);
        onCopied.run();
    }

    @FXML
    private void onShowSummary() {
        if (copyDatabaseResultDto == null) return;
        copyDatabaseSummaryView.show(statusLabel.getScene().getWindow(), copyDatabaseResultDto);
    }

    @FXML
    private void onClose() {
        if (isRunning) return;
        closeSessions();
        ((Stage) closeButton.getScene().getWindow()).close();
    }

    private String getTargetConnectionUuid() {
        Map<String, Object> targetConnection = targetConnectionComboBox.getValue();
        return targetConnection == null ? "" : getTrimmedString(targetConnection.get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    private void setRunning(boolean isRunning) {
        this.isRunning = isRunning;
        isCancelRequested = false;
        copyButton.setDisable(false);
        copyButton.setText(isRunning ? __("Parar") : __("Copiar"));
        closeButton.setDisable(isRunning);
        summaryButton.setDisable(isRunning || copyDatabaseResultDto == null);
        for (javafx.scene.Node node : List.of(objectsTreeView, targetConnectionComboBox, targetDatabaseComboBox, structureOnlyRadio,
            dropIfExistsCheckBox, bulkInsertCheckBox, ignoreDefinerCheckBox, copyTriggersCheckBox)) {
            node.setDisable(isRunning);
        }
        applyEngineMode();
    }

    private void setStatus(String status) {
        statusLabel.getStyleClass().removeAll(STYLE_STATUS_ERROR, STYLE_STATUS_OK);
        statusLabel.setText(status);
    }

    private void setErrorStatus(String status) {
        setStatus(status);
        statusLabel.getStyleClass().add(STYLE_STATUS_ERROR);
    }

    private void setOkStatus(String status) {
        setStatus(status);
        statusLabel.getStyleClass().add(STYLE_STATUS_OK);
    }

    private void closeSessions() {
        TargetSessionFactory.getInstance().closeSessions(dialogSessionPrefix);
    }
}
