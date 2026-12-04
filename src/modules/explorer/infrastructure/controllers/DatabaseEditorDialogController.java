package modules.explorer.infrastructure.controllers;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.views.SqlCodeArea;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.application.alterdatabase.AlterDatabaseDto;
import modules.explorer.application.alterdatabase.AlterDatabaseResultDto;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsDto;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsResultDto;
import modules.explorer.application.alterdatabase.AlterDatabaseService;
import modules.explorer.application.getdatabaseoptions.GetDatabaseOptionsService;

/**
 * El "Alter Database": en MySQL/MariaDB juego de caracteres y cotejamiento por defecto, cifrado por defecto (MySQL 8),
 * solo lectura (MySQL 8.0.22+) y comentario (MariaDB 10.5+); en PostgreSQL propietario y comentario del esquema; en SQL
 * Server cotejamiento y solo lectura. Con el SQL que se va a ejecutar a la vista. Lo que el motor o el
 * servidor no dan sale desactivado. Al guardar, onSaved recibe el nombre de la BD (el arbol la recarga).
 */
public final class DatabaseEditorDialogController extends AbstractFxController {

    private static final String PATH_DIALOG = "/modules/explorer/infrastructure/views/database-editor-dialog.fxml";

    @FXML
    private Label databaseNameLabel;
    @FXML
    private ComboBox<String> characterSetComboBox;
    @FXML
    private ComboBox<String> collationComboBox;
    @FXML
    private CheckBox encryptionCheckBox;
    @FXML
    private CheckBox readOnlyCheckBox;
    @FXML
    private TextField commentField;
    @FXML
    private ComboBox<String> ownerComboBox;
    @FXML
    private Label noteLabel;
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
    private String dbEngine = SqlDialect.MYSQL;
    private DatabaseOptionsEntity originalDatabaseOptionsEntity;
    private Map<String, List<String>> collationsByCharacterSet = Map.of();
    private Consumer<String> onSaved = databaseName -> { };
    private final SqlCodeArea sqlViewer = SqlCodeArea.getViewerInstance();

    /**
     * Abre el dialogo (no bloquea) y lee la BD en segundo plano.
     */
    public static void open(Window owner, String connectionUuid, String sessionKey, String databaseName, Consumer<String> onSaved) {
        LoadedDialog<DatabaseEditorDialogController> loadedDialog = loadDialog(DatabaseEditorDialogController.class, PATH_DIALOG, owner, __("Alterar BD {0}", databaseName));
        DatabaseEditorDialogController databaseEditorDialogController = loadedDialog.controller();
        Stage dialogStage = loadedDialog.stage();
        databaseEditorDialogController.setup(connectionUuid, sessionKey, databaseName, onSaved);
        dialogStage.show();
    }

    private void setup(String connectionUuid, String sessionKey, String databaseName, Consumer<String> onSaved) {
        this.connectionUuid = connectionUuid;
        this.sessionKey = sessionKey;
        this.dbEngine = TargetSessionFactory.getInstance().getDbEngine(connectionUuid);
        this.onSaved = onSaved;
        databaseNameLabel.setText(databaseName);
        sqlContainer.getChildren().add(sqlViewer.getScrollPane());
        saveButton.setDisable(true);
        setStatus(__("Leyendo la BD..."));
        GetDatabaseOptionsDto getDatabaseOptionsDto = GetDatabaseOptionsDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.CONNECTION_UUID, connectionUuid, ExplorerKeyEnum.SESSION_KEY, sessionKey, ExplorerKeyEnum.DB_NAME, databaseName
        ));
        Task<GetDatabaseOptionsResultDto> getDatabaseOptionsTask = new Task<>() {
            @Override
            protected GetDatabaseOptionsResultDto call() throws SQLException {
                return GetDatabaseOptionsService.getInstance().invoke(getDatabaseOptionsDto);
            }
        };
        getDatabaseOptionsTask.setOnSucceeded(event -> showOptions(getDatabaseOptionsTask.getValue()));
        getDatabaseOptionsTask.setOnFailed(event -> setStatus(getErrorMessage(getDatabaseOptionsTask.getException())));
        startDaemon(getDatabaseOptionsTask, "database-editor-read");
    }

    private void showOptions(GetDatabaseOptionsResultDto resultDto) {
        originalDatabaseOptionsEntity = DatabaseOptionsEntity.fromPrimitives(resultDto.getDatabaseOptions());
        collationsByCharacterSet = resultDto.getCollationsByCharacterSet();
        noteLabel.setText(getEngineNote());
        setupOption(characterSetComboBox, originalDatabaseOptionsEntity.isCharacterSetSupported());
        setupOption(collationComboBox, originalDatabaseOptionsEntity.isCollationSupported());
        setupOption(ownerComboBox, originalDatabaseOptionsEntity.isOwnerSupported());
        ownerComboBox.getItems().setAll(resultDto.getOwners());
        ownerComboBox.setValue(originalDatabaseOptionsEntity.owner());
        // sin juegos de caracteres (SQL Server), los cotejamientos vienen todos bajo el juego ""
        if (originalDatabaseOptionsEntity.isCharacterSetSupported()) characterSetComboBox.getItems().setAll(collationsByCharacterSet.keySet());
        characterSetComboBox.setValue(originalDatabaseOptionsEntity.characterSet());
        collationComboBox.getItems().setAll(collationsByCharacterSet.getOrDefault(originalDatabaseOptionsEntity.characterSet(), List.of()));
        collationComboBox.setValue(originalDatabaseOptionsEntity.collation());
        characterSetComboBox.valueProperty().addListener((observable, oldCharacterSet, newCharacterSet) -> {
            // al cambiar de juego, su cotejamiento por defecto (el primero)
            List<String> collations = collationsByCharacterSet.getOrDefault(newCharacterSet, List.of());
            collationComboBox.getItems().setAll(collations);
            collationComboBox.setValue(collations.isEmpty() ? "" : collations.getFirst());
        });
        setupOption(encryptionCheckBox, originalDatabaseOptionsEntity.isEncryptionSupported());
        encryptionCheckBox.setSelected(originalDatabaseOptionsEntity.isEncrypted());
        setupOption(readOnlyCheckBox, originalDatabaseOptionsEntity.isReadOnlySupported());
        readOnlyCheckBox.setSelected(originalDatabaseOptionsEntity.isReadOnly());
        setupOption(commentField, originalDatabaseOptionsEntity.isCommentSupported());
        commentField.setText(originalDatabaseOptionsEntity.comment());

        collationComboBox.valueProperty().addListener((observable, oldValue, newValue) -> refreshSqlPreview());
        encryptionCheckBox.selectedProperty().addListener((observable, oldValue, newValue) -> refreshSqlPreview());
        readOnlyCheckBox.selectedProperty().addListener((observable, oldValue, newValue) -> refreshSqlPreview());
        commentField.textProperty().addListener((observable, oldValue, newValue) -> refreshSqlPreview());
        ownerComboBox.valueProperty().addListener((observable, oldValue, newValue) -> refreshSqlPreview());
        refreshSqlPreview();
        setStatus("");
    }

    /**
     * Lo que conviene saber antes de guardar, segun el motor.
     */
    private String getEngineNote() {
        return switch (dbEngine) {
            case SqlDialect.PGSQL -> __("En PostgreSQL la BD del árbol es un esquema: se cambian su propietario y su comentario.");
            case SqlDialect.MSSQL -> __("Cambiar el cotejamiento o el modo de solo lectura echa a las demás sesiones de la BD. El cotejamiento nuevo es el de las columnas nuevas: las que ya existen no cambian.");
            default -> __("El juego de caracteres y el cotejamiento son los de las tablas nuevas: las que ya existen no cambian.");
        };
    }

    /**
     * Lo que el motor o el servidor no dan: desactivado y con el porque en el tooltip.
     */
    private void setupOption(Control control, boolean isSupported) {
        control.setDisable(!isSupported);
        if (!isSupported) control.setTooltip(new Tooltip(__("Este servidor no tiene esta opción")));
    }

    private DatabaseOptionsEntity getEditedDatabaseOptionsEntity() {
        return originalDatabaseOptionsEntity.withEdited(
            characterSetComboBox.getValue() == null ? "" : characterSetComboBox.getValue(),
            collationComboBox.getValue() == null ? "" : collationComboBox.getValue(),
            encryptionCheckBox.isSelected(),
            readOnlyCheckBox.isSelected(),
            commentField.getText(),
            ownerComboBox.getValue() == null ? "" : ownerComboBox.getValue()
        );
    }

    private void refreshSqlPreview() {
        if (originalDatabaseOptionsEntity == null) return;
        String alterSql = DatabaseAlterSqlBuilder.getInstance(dbEngine).getAlterSql(originalDatabaseOptionsEntity, getEditedDatabaseOptionsEntity());
        sqlViewer.setSql(alterSql.isEmpty() ? "-- " + __("No hay nada que cambiar") : alterSql + ";");
        saveButton.setDisable(alterSql.isEmpty());
    }

    @FXML
    private void onSave() {
        if (originalDatabaseOptionsEntity == null) return;
        saveDatabase(false);
    }

    private void saveDatabase(boolean isConfirmed) {
        AlterDatabaseDto alterDatabaseDto = AlterDatabaseDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.CONNECTION_UUID, connectionUuid, ExplorerKeyEnum.SESSION_KEY, sessionKey, ExplorerKeyEnum.ORIGINAL, originalDatabaseOptionsEntity.toPrimitives(), ExplorerKeyEnum.EDITED, getEditedDatabaseOptionsEntity().toPrimitives(), ExplorerKeyEnum.IS_CONFIRMED, isConfirmed
        ));
        saveButton.setDisable(true);
        setStatus(__("Guardando..."));
        Task<AlterDatabaseResultDto> alterDatabaseTask = new Task<>() {
            @Override
            protected AlterDatabaseResultDto call() throws SQLException {
                return AlterDatabaseService.getInstance().invoke(alterDatabaseDto);
            }
        };
        alterDatabaseTask.setOnSucceeded(event -> {
            onSaved.accept(originalDatabaseOptionsEntity.databaseName());
            ((Stage) closeButton.getScene().getWindow()).close();
        });
        alterDatabaseTask.setOnFailed(event -> {
            saveButton.setDisable(false);
            Throwable throwable = alterDatabaseTask.getException();
            if (isPreconditionRequired(throwable)) {
                setStatus("");
                if (isConfirmed(throwable.getMessage() + ".\n\n" + __("¿Guardar igualmente?"))) saveDatabase(true);
                return;
            }
            setStatus(getErrorMessage(throwable));
            showError(throwable);
        });
        startDaemon(alterDatabaseTask, "database-editor-save");
    }

    @FXML
    private void onClose() {
        ((Stage) closeButton.getScene().getWindow()).close();
    }

    private void setStatus(String status) {
        statusLabel.setText(status);
    }
}
