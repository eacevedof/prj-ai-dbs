package modules.connections.infrastructure.repositories;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Lo que hay en el disco en la ruta de una conexion SQLite local: una carpeta, un fichero o nada.
 */
public final class SqliteFilesReaderDiskRepository {

    private SqliteFilesReaderDiskRepository() {
    }

    public static SqliteFilesReaderDiskRepository getInstance() {
        return new SqliteFilesReaderDiskRepository();
    }

    public boolean isFolder(String sqlitePath) {
        return Files.isDirectory(Path.of(sqlitePath));
    }

    public boolean isFile(String sqlitePath) {
        return Files.isRegularFile(Path.of(sqlitePath));
    }
}
