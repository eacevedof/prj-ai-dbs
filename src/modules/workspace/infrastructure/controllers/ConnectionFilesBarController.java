package modules.workspace.infrastructure.controllers;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javafx.concurrent.Task;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.files.application.savefilesfolder.SaveFilesFolderDto;
import modules.files.application.savefilesfolder.SaveFilesFolderResultDto;
import modules.files.application.syncfilesfolder.SyncFilesFolderDto;
import modules.files.application.syncfilesfolder.SyncFilesFolderResultDto;
import modules.files.application.savefilesfolder.SaveFilesFolderService;
import modules.files.application.syncfilesfolder.SyncFilesFolderService;

/**
 * La barra del motor "Ficheros" de la pestaña de conexion (ConnectionTabController): cargar la carpeta en el SQLite de
 * trabajo al abrir o al recargar, y "Guardar en ficheros". Sus controles estan en connection-tab.fxml.
 */
final class ConnectionFilesBarController extends AbstractFxController {

    private final ConnectionTabController connectionTab;

    ConnectionFilesBarController(ConnectionTabController connectionTab) {
        this.connectionTab = connectionTab;
    }

    /**
     * Motor "Ficheros": carga en el SQLite de trabajo los ficheros nuevos o cambiados de la carpeta (todos si
     * isReloadForced) y al acabar recarga el arbol. Un fichero que no se pudo leer se avisa sin parar a los demas.
     */
    void syncFilesFolder(boolean isReloadForced) {
        SyncFilesFolderDto syncFilesFolderDto = SyncFilesFolderDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionTab.connectionUuid,
            "sessionKey", getFilesSessionKey(),
            "isReloadForced", isReloadForced
        ));
        setFilesStatus(__("Cargando ficheros..."));
        Task<SyncFilesFolderResultDto> syncTask = new Task<>() {
            @Override
            protected SyncFilesFolderResultDto call() throws SQLException {
                return SyncFilesFolderService.getInstance().invoke(syncFilesFolderDto);
            }
        };
        syncTask.setOnSucceeded(event -> {
            SyncFilesFolderResultDto syncFilesFolderResultDto = syncTask.getValue();
            setFilesStatus(__("{0} fichero(s) cargado(s), {1} sin cambios", syncFilesFolderResultDto.getLoadedCount(), syncFilesFolderResultDto.getUnchangedCount()));
            connectionTab.schemaCache.clear();
            connectionTab.explorerTreeController.loadDatabases();
            if (!syncFilesFolderResultDto.getErrors().isEmpty()) showErrorMessage(String.join("\n", syncFilesFolderResultDto.getErrors()));
        });
        syncTask.setOnFailed(event -> {
            setFilesStatus(getErrorMessage(syncTask.getException()));
            showError(syncTask.getException());
        });
        startDaemon(syncTask, "files-sync");
    }

    /**
     * "Guardar en ficheros": solo se reescriben los ficheros cuya tabla cambio.
     */

    void saveFiles() {
        SaveFilesFolderDto saveFilesFolderDto = SaveFilesFolderDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionTab.connectionUuid,
            "sessionKey", getFilesSessionKey()
        ));
        connectionTab.saveFilesButton.setDisable(true);
        setFilesStatus(__("Guardando ficheros..."));
        Task<SaveFilesFolderResultDto> saveTask = new Task<>() {
            @Override
            protected SaveFilesFolderResultDto call() throws SQLException, IOException {
                return SaveFilesFolderService.getInstance().invoke(saveFilesFolderDto);
            }
        };
        saveTask.setOnSucceeded(event -> {
            connectionTab.saveFilesButton.setDisable(false);
            SaveFilesFolderResultDto saveFilesFolderResultDto = saveTask.getValue();
            List<String> writtenFileNames = new ArrayList<>(saveFilesFolderResultDto.getSavedFileNames());
            writtenFileNames.addAll(saveFilesFolderResultDto.getCreatedFileNames());
            setFilesStatus(writtenFileNames.isEmpty()
                ? __("Nada que guardar: los ficheros ya están al día")
                : __("Guardado: {0}", String.join(", ", writtenFileNames)));
        });
        saveTask.setOnFailed(event -> {
            connectionTab.saveFilesButton.setDisable(false);
            setFilesStatus(getErrorMessage(saveTask.getException()));
            showError(saveTask.getException());
        });
        startDaemon(saveTask, "files-save");
    }

    /**
     * Se pregunta antes: lo editado y no guardado se pierde.
     */

    void reloadFiles() {
        if (!isConfirmed(__("¿Volver a leer todos los ficheros de la carpeta? Se pierde lo que no hayas guardado."))) return;
        syncFilesFolder(true);
    }

    private String getFilesSessionKey() {
        return connectionTab.connectionTabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.FILES;
    }

    private void setFilesStatus(String status) {
        connectionTab.filesStatusLabel.setText(status);
    }
}
