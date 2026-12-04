package modules.query.infrastructure.controllers;

import java.sql.SQLException;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import javafx.concurrent.Task;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.domain.exceptions.InfraException;

import static core.config.Global.__;

import modules.query.domain.enums.QueryMessageEnum;
import modules.query.domain.enums.TableReadOnlyReasonEnum;
import modules.query.domain.entities.TableEditabilityEntity;
import modules.query.domain.services.TableEditSession;
import modules.query.application.applytablechanges.ApplyTableChangesDto;
import modules.query.application.applytablechanges.ApplyTableChangesService;
import modules.query.infrastructure.views.ResultGridPane;

/**
 * Feature 6: la edicion de una rejilla contra su tabla, la misma en la pestaña Datos y en el resultado de un SELECT
 * de una sola tabla (como SQLyog). Si se puede editar lo decide el servicio (TableEditabilityChecker: clave primaria
 * entera en el resultado, columnas de la tabla, BLOB/BIT/binarias de solo lectura); aqui se ensena el motivo y se
 * guardan los cambios juntos en una transaccion, confirmando antes los borrados y, en una conexion de produccion, el
 * guardado. Si el guardado falla, ensena el error: los cambios se quedan en la rejilla para corregirlos y la
 * transaccion ya se deshizo.
 */
public final class TableGridEditController extends AbstractFxController {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String tableName;
    private TableEditSession tableEditSession;
    private String readOnlyReason;
    private boolean isSaving;

    /**
     * Al acabar de guardar: las filas afectadas y, siempre, onFinished (tambien si falla o el usuario no confirma).
     */
    public interface SaveHandler {
        void onSaved(int affectedRows);
        void onFinished();
    }

    private TableGridEditController(String connectionUuid, String sessionKey, String databaseName, String tableName) {
        this.connectionUuid = connectionUuid;
        this.sessionKey = sessionKey;
        this.databaseName = databaseName;
        this.tableName = tableName;
    }

    public static TableGridEditController getInstance(String connectionUuid, String sessionKey, String databaseName, String tableName) {
        return new TableGridEditController(connectionUuid, sessionKey, databaseName, tableName);
    }

    /**
     * Hace editable la rejilla si se puede; si no, deja el motivo en getReadOnlyReason. editability: lo que decidio el
     * servicio (TableEditabilityEntity.toPrimitives, de GetTableDataService o GetTableEditabilityService).
     */
    public void enableEditing(ResultGridPane resultGridPane, List<String> columnNames, Map<String, Object> editability, Runnable onEdited) {
        tableEditSession = null;
        TableEditabilityEntity tableEditabilityEntity = TableEditabilityEntity.fromPrimitives(editability);
        readOnlyReason = getReadOnlyReasonText(tableEditabilityEntity.getReadOnlyReason());
        if (readOnlyReason != null) return;

        tableEditSession = TableEditSession.getInstance(
            columnNames, new LinkedHashSet<>(tableEditabilityEntity.getPrimaryKeyColumns()), new HashSet<>(tableEditabilityEntity.getAutoIncrementColumns())
        );
        resultGridPane.enableEditing(tableEditSession, new HashSet<>(tableEditabilityEntity.getReadOnlyColumnIndexes()), onEdited);
    }

    /**
     * Tras enableEditing: null si la rejilla quedo editable; si no, el motivo (para ensenarlo).
     */
    public String getReadOnlyReason() {
        return readOnlyReason;
    }

    /**
     * La frase del motivo (TableReadOnlyReasonEnum); null si se edita.
     */
    private String getReadOnlyReasonText(String readOnlyReasonKey) {
        return switch (readOnlyReasonKey) {
            case TableReadOnlyReasonEnum.NONE -> null;
            case TableReadOnlyReasonEnum.TABLE_NOT_FOUND -> __("Solo lectura: no se encuentra la tabla {0}", tableName);
            case TableReadOnlyReasonEnum.NO_PRIMARY_KEY -> __("Solo lectura: vista o tabla sin clave primaria");
            case TableReadOnlyReasonEnum.REPEATED_COLUMNS -> __("Solo lectura: hay columnas repetidas");
            case TableReadOnlyReasonEnum.NOT_TABLE_COLUMNS -> __("Solo lectura: hay columnas que no son de la tabla");
            case TableReadOnlyReasonEnum.PRIMARY_KEY_MISSING -> __("Solo lectura: el resultado no trae toda la clave primaria");
            default -> __("Solo lectura: la clave primaria es binaria");
        };
    }

    public boolean hasPendingChanges() {
        return tableEditSession != null && tableEditSession.hasChanges();
    }

    public int getChangeCount() {
        return tableEditSession == null ? 0 : tableEditSession.getChangeCount();
    }

    /**
     * Guarda (Ctrl+S o el boton): pide confirmar los borrados y, si la conexion es de produccion y el servicio lo pide,
     * el guardado. Mientras se guarda, otro Ctrl+S no lanza un segundo guardado.
     */
    public void save(SaveHandler saveHandler) {
        if (isSaving) return;
        if (!hasPendingChanges()) {
            saveHandler.onFinished();
            return;
        }
        int deletedCount = tableEditSession.getDeletedCount();
        if (deletedCount > 0 && !isRowsDeleteConfirmed(deletedCount)) {
            saveHandler.onFinished();
            return;
        }
        applyChanges(false, saveHandler);
    }

    /**
     * isProductionConfirmed viaja al servicio: el usuario ya acepto guardar en una conexion de produccion.
     */
    private void applyChanges(boolean isProductionConfirmed, SaveHandler saveHandler) {
        isSaving = true;
        ApplyTableChangesDto applyTableChangesDto = ApplyTableChangesDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionUuid,
            "sessionKey", sessionKey,
            "databaseName", databaseName,
            "tableName", tableName,
            "changes", tableEditSession.getChanges(),
            "isConfirmed", isProductionConfirmed
        ));
        Task<Integer> saveTask = new Task<>() {
            @Override
            protected Integer call() throws SQLException {
                return ApplyTableChangesService.getInstance().invoke(applyTableChangesDto).getAffectedRows();
            }
        };
        saveTask.setOnSucceeded(event -> {
            isSaving = false;
            tableEditSession = null;
            saveHandler.onFinished();
            saveHandler.onSaved(saveTask.getValue());
        });
        saveTask.setOnFailed(event -> {
            isSaving = false;
            Throwable exception = saveTask.getException();
            boolean isProductionPrompt = isPreconditionRequired(exception);
            if (isProductionPrompt && isProductionSaveConfirmed(exception.getMessage())) {
                applyChanges(true, saveHandler);
                return;
            }
            saveHandler.onFinished();
            if (!isProductionPrompt) showSaveError(exception);
        });
        startDaemon(saveTask, "save-table-changes");
    }

    /**
     * Como SQLyog ("Do you really want to delete...?"), pero al guardar: hasta entonces el borrado solo tacha la fila.
     * El boton por defecto es No.
     */
    private boolean isRowsDeleteConfirmed(int deletedCount) {
        ButtonType deleteButtonType = new ButtonType(__("Borrar"), ButtonBar.ButtonData.OK_DONE);
        ButtonType keepButtonType = new ButtonType(__("No"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(Alert.AlertType.WARNING, __("Se borran {0} fila(s) de {1}. ¿Seguir?", deletedCount, tableName), deleteButtonType, keepButtonType);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setTitle(__("Borrar filas"));
        alert.setHeaderText(null);
        ((Button) alert.getDialogPane().lookupButton(deleteButtonType)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(keepButtonType)).setDefaultButton(true);
        return alert.showAndWait().filter(deleteButtonType::equals).isPresent();
    }

    private boolean isProductionSaveConfirmed(String message) {
        ButtonType saveButtonType = new ButtonType(__("Guardar en producción"), ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.WARNING, message, saveButtonType, ButtonType.CANCEL);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setTitle(__("Conexión de producción"));
        alert.setHeaderText(__("Cambios en PRODUCCIÓN"));
        ((Button) alert.getDialogPane().lookupButton(saveButtonType)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        return alert.showAndWait().filter(saveButtonType::equals).isPresent();
    }

    private void showSaveError(Throwable exception) {
        if (exception instanceof SQLException || exception instanceof InfraException) {
            showErrorMessage(__(QueryMessageEnum.CHANGES_NOT_SAVED_X, getErrorMessage(exception)));
            return;
        }
        showError(exception);
    }
}
