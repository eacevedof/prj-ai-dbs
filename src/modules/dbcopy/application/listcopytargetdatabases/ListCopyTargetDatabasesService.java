package modules.dbcopy.application.listcopytargetdatabases;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.explorer.application.listdatabases.ListDatabasesDto;
import modules.explorer.application.listdatabases.ListDatabasesService;

import modules.dbcopy.domain.enums.DbCopyMessageEnum;
import modules.dbcopy.domain.exceptions.DbCopyException;

/**
 * Las BD destino validas del dialogo de copiar BD y el nombre que se deja escrito: en la misma conexion, la BD de
 * origen no puede ser destino (la copia la borraria); en otra, se propone el nombre del origen. SQLite por el tunel PHP
 * no crea BDs: solo vale la suya (main). En local, una BD nueva es un fichero &lt;bd&gt;.sqlite junto al de la conexion
 * (CopyBetweenEnginesStrategy). Hace red: la UI lo llama fuera del hilo de JavaFX.
 */
public final class ListCopyTargetDatabasesService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ListDatabasesService listDatabasesService;

    private ListCopyTargetDatabasesDto listCopyTargetDatabasesDto;

    private ListCopyTargetDatabasesService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.listDatabasesService = ListDatabasesService.getInstance();
    }

    public static ListCopyTargetDatabasesService getInstance() {
        return new ListCopyTargetDatabasesService();
    }

    /**
     * @throws DbCopyException
     * @throws SQLException si no se pueden leer las BD del destino: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ListCopyTargetDatabasesResultDto invoke(ListCopyTargetDatabasesDto listCopyTargetDatabasesDto) throws SQLException {
        this.listCopyTargetDatabasesDto = listCopyTargetDatabasesDto;
        failIfWrongInput();
        String targetConnectionUuid = listCopyTargetDatabasesDto.getTargetConnectionUuid();
        String sourceDatabase = listCopyTargetDatabasesDto.getSourceDatabase();
        String typedDatabase = listCopyTargetDatabasesDto.getTypedDatabase();
        List<String> databaseNames = listDatabasesService.invoke(ListDatabasesDto.fromPrimitives(Primitives.of(
            "connectionUuid", targetConnectionUuid,
            "sessionKey", listCopyTargetDatabasesDto.getSessionKey()
        ))).getDatabaseNames();

        boolean isSourceConnection = targetConnectionUuid.equals(listCopyTargetDatabasesDto.getSourceConnectionUuid());
        List<String> targetNames = isSourceConnection
            ? databaseNames.stream().filter(databaseName -> !databaseName.equals(sourceDatabase)).toList()
            : databaseNames;
        String targetDatabase = typedDatabase;
        if (isSourceConnection && typedDatabase.equals(sourceDatabase)) targetDatabase = "";
        else if (!isSourceConnection && typedDatabase.isBlank()) targetDatabase = sourceDatabase;

        ConnectionEntity targetConnectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(targetConnectionUuid);
        boolean isSqliteTarget = targetConnectionEntity != null && DbEngineEnum.SQLITE.equals(targetConnectionEntity.getDbEngine());
        boolean isTunnelSqliteTarget = isSqliteTarget && targetConnectionEntity.isHttpEnabled();
        if (isTunnelSqliteTarget && !targetNames.contains(targetDatabase) && !targetNames.isEmpty()) targetDatabase = targetNames.getFirst();

        return ListCopyTargetDatabasesResultDto.fromPrimitives(Primitives.of(
            "databaseNames", targetNames,
            "targetDatabase", targetDatabase,
            "isNewTargetDatabase", !targetDatabase.isBlank() && !databaseNames.contains(targetDatabase),
            "isSqliteTarget", isSqliteTarget
        ));
    }

    /**
     * @throws DbCopyException
     */
    private void failIfWrongInput() {
        if (listCopyTargetDatabasesDto.getTargetConnectionUuid().isEmpty()) {
            throw DbCopyException.badRequestCustom(__(DbCopyMessageEnum.FIELD_IS_REQUIRED_X, "targetConnectionUuid"));
        }
    }
}
