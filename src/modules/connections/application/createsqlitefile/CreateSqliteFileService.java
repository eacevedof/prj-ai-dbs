package modules.connections.application.createsqlitefile;

import java.io.IOException;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.infrastructure.repositories.SqliteFilesReaderDiskRepository;
import modules.connections.infrastructure.repositories.SqliteFilesWriterDiskRepository;
import modules.connections.domain.exceptions.ConnectionsException;

/**
 * El fichero de un SQLite local que no existe, creado vacio en esa ruta exacta (y sus carpetas): lo pide la UI tras
 * una SqliteFileNotFoundException al conectar, probar o guardar, si el usuario acepta. Un fichero de 0 bytes es una BD
 * SQLite vacia valida. Si ya existe, no se toca.
 */
public final class CreateSqliteFileService {

    private final SqliteFilesReaderDiskRepository sqliteFilesReaderDiskRepository;
    private final SqliteFilesWriterDiskRepository sqliteFilesWriterDiskRepository;

    private CreateSqliteFileDto createSqliteFileDto;

    private CreateSqliteFileService() {
        this.sqliteFilesReaderDiskRepository = SqliteFilesReaderDiskRepository.getInstance();
        this.sqliteFilesWriterDiskRepository = SqliteFilesWriterDiskRepository.getInstance();
    }

    public static CreateSqliteFileService getInstance() {
        return new CreateSqliteFileService();
    }

    /**
     * @throws ConnectionsException si falta la ruta o es una carpeta
     * @throws IOException si no se puede crear
     */
    public CreateSqliteFileResultDto invoke(CreateSqliteFileDto createSqliteFileDto) throws IOException {
        this.createSqliteFileDto = createSqliteFileDto;
        failIfWrongInput();
        return CreateSqliteFileResultDto.fromPrimitives(Primitives.of(
            "sqlitePath", sqliteFilesWriterDiskRepository.createEmptyFile(createSqliteFileDto.getSqlitePath())
        ));
    }

    /**
     * @throws ConnectionsException
     */
    private void failIfWrongInput() {
        String sqlitePath = createSqliteFileDto.getSqlitePath();
        if (sqlitePath.isEmpty()) {
            throw ConnectionsException.badRequestCustom(__(ConnectionsMessageEnum.FIELD_IS_REQUIRED_X, "sqlitePath"));
        }
        if (sqliteFilesReaderDiskRepository.isFolder(sqlitePath)) {
            throw ConnectionsException.badRequestCustom(__(ConnectionsMessageEnum.SQLITE_PATH_X_IS_A_FOLDER, sqlitePath));
        }
    }
}
