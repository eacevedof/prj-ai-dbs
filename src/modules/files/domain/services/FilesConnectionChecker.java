package modules.files.domain.services;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;

import modules.files.domain.enums.FilesMessageEnum;
import modules.files.domain.exceptions.FilesException;

/**
 * Lo que comparten cargar (SyncFilesFolderService) y guardar (SaveFilesFolderService) la carpeta de una conexion
 * "Ficheros": la conexion tiene que existir y ser de Ficheros. El servicio la lee y se la pasa.
 */
public final class FilesConnectionChecker {

    private FilesConnectionChecker() {
    }

    public static FilesConnectionChecker getInstance() {
        return new FilesConnectionChecker();
    }

    /**
     * @throws FilesException 404 si no existe (connectionEntity null); 400 si no es de Ficheros
     */
    public void failIfNotFilesConnection(ConnectionEntity connectionEntity, String connectionUuid) {
        if (connectionEntity == null) {
            throw FilesException.notFoundCustom(__(FilesMessageEnum.CONNECTION_X_NOT_FOUND, connectionUuid));
        }
        if (!DbEngineEnum.FILES.equals(connectionEntity.getDbEngine())) {
            throw FilesException.badRequestCustom(__(FilesMessageEnum.CONNECTION_X_IS_NOT_FILES, connectionEntity.getConnectionName()));
        }
    }
}
