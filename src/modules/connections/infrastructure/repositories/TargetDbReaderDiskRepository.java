package modules.connections.infrastructure.repositories;

import java.io.File;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Locale;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;

/**
 * La "BD" de una conexion de Ficheros: una carpeta (o un fichero) del disco.
 */
public final class TargetDbReaderDiskRepository extends AbstractTargetDbReaderRepository {

    private TargetDbReaderDiskRepository() {
    }

    public static TargetDbReaderDiskRepository getInstance() {
        return new TargetDbReaderDiskRepository();
    }

    /**
     * No hay servidor: probar es ver que la carpeta existe y cuantos CSV y JSON tiene, o que el fichero concreto existe
     * y es de datos.
     * @throws SQLException si no existe
     */
    @Override
    public String getServerVersion(ConnectionEntity connectionEntity) throws SQLException {
        File folder = new File(connectionEntity.getDatabaseName());
        if (folder.isFile() && DbEngineEnum.FILES_EXTENSIONS.contains(getExtension(folder.getName()))) {
            return __(ConnectionsMessageEnum.FILES_FILE_X_OK, folder.getAbsolutePath());
        }
        File[] folderFiles = folder.listFiles();
        if (!folder.isDirectory() || folderFiles == null) {
            throw new SQLException(__(ConnectionsMessageEnum.FILES_FOLDER_X_NOT_FOUND, folder.getAbsolutePath()));
        }
        long dataFilesCount = Arrays.stream(folderFiles)
            .filter(File::isFile)
            .filter(file -> DbEngineEnum.FILES_EXTENSIONS.contains(getExtension(file.getName())))
            .count();
        return __(ConnectionsMessageEnum.FILES_FOLDER_X_WITH_X_FILES, folder.getAbsolutePath(), dataFilesCount);
    }

    private String getExtension(String fileName) {
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex == -1 ? "" : fileName.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }
}
