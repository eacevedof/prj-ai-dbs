package modules.connections.application.createconnection;

import java.io.IOException;
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import modules.shared.infrastructure.components.uuid.UuidGenerator;
import modules.shared.domain.exceptions.FieldsException;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsConfigEnum;
import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.domain.services.ConnectionDefaultsResolver;
import modules.connections.domain.services.ConnectionFieldsValidator;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.infrastructure.repositories.ConnectionsWriterSqliteRepository;
import modules.connections.infrastructure.repositories.SqliteFilesReaderDiskRepository;
import modules.connections.infrastructure.repositories.SqliteFilesWriterDiskRepository;
import modules.connections.domain.exceptions.ConnectionsException;
import modules.connections.domain.exceptions.SqliteFileNotFoundException;

/**
 * db_engine vacio -> mysql; puerto 0 (vacio) -> el del motor.
 */
public final class CreateConnectionService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ConnectionsWriterSqliteRepository connectionsWriterSqliteRepository;
    private final SqliteFilesReaderDiskRepository sqliteFilesReaderDiskRepository;
    private final SqliteFilesWriterDiskRepository sqliteFilesWriterDiskRepository;
    private final ConnectionDefaultsResolver connectionDefaultsResolver;
    private final ConnectionFieldsValidator connectionFieldsValidator;
    private final UuidGenerator uuidGenerator;
    private final DateTimer dateTimer;

    private CreateConnectionDto createConnectionDto;
    private ConnectionEntity connectionEntity;

    private CreateConnectionService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.connectionsWriterSqliteRepository = ConnectionsWriterSqliteRepository.getInstance();
        this.sqliteFilesReaderDiskRepository = SqliteFilesReaderDiskRepository.getInstance();
        this.sqliteFilesWriterDiskRepository = SqliteFilesWriterDiskRepository.getInstance();
        this.connectionDefaultsResolver = ConnectionDefaultsResolver.getInstance();
        this.connectionFieldsValidator = ConnectionFieldsValidator.getInstance();
        this.uuidGenerator = UuidGenerator.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static CreateConnectionService getInstance() {
        return new CreateConnectionService();
    }

    /**
     * @throws FieldsException
     * @throws ConnectionsException
     * @throws SqliteFileNotFoundException si el .sqlite de un SQLite local no existe
     * @throws IOException si no se puede crear el .sqlite vacio de una carpeta
     */
    public CreateConnectionResultDto invoke(CreateConnectionDto createConnectionDto) throws IOException {
        this.createConnectionDto = createConnectionDto;
        String dbEngine = createConnectionDto.getDbEngine();
        int port = createConnectionDto.getPort();
        connectionEntity = ConnectionEntity.fromPrimitives(Primitives.merge(Primitives.of(
            ConnectionsKeyEnum.CONNECTION_UUID, uuidGenerator.getUniqueIdWithPrefix(ConnectionsConfigEnum.CONNECTION_UUID_PREFIX),
            ConnectionsKeyEnum.CONNECTION_NAME, createConnectionDto.getConnectionName(),
            ConnectionsKeyEnum.DB_ENGINE, connectionDefaultsResolver.getDbEngine(dbEngine),
            ConnectionsKeyEnum.HOST, createConnectionDto.getHost(),
            ConnectionsKeyEnum.PORT, connectionDefaultsResolver.getPort(dbEngine, port),
            ConnectionsKeyEnum.USER_NAME, createConnectionDto.getUserName(),
            ConnectionsKeyEnum.USER_PASSWORD, createConnectionDto.getUserPassword(),
            ConnectionsKeyEnum.DATABASE_NAME, createConnectionDto.getDatabaseName(),
            ConnectionsKeyEnum.COLOR_HEX, createConnectionDto.getColorHex(),
            ConnectionsKeyEnum.IS_PRODUCTION, createConnectionDto.isProduction(),
            ConnectionsKeyEnum.CREATED_AT, dateTimer.getNowDt()
        ), getTunnelPrimitives()));

        connectionFieldsValidator.failIfWrongFields(connectionEntity);
        failIfNameExists();
        loadSqliteFileIfFolder();

        int connectionId = connectionsWriterSqliteRepository.insertConnection(connectionEntity);
        ConnectionEntity createdConnectionEntity = connectionsReaderSqliteRepository.getConnectionById(connectionId);
        return CreateConnectionResultDto.fromPrimitives(Primitives.of(
            "connection", createdConnectionEntity.toPrimitives(),
            "connectionUuid", createdConnectionEntity.getConnectionUuid()
        ));
    }

    /**
     * @throws ConnectionsException 409 si otra conexion ya se llama asi
     */
    private void failIfNameExists() {
        String connectionName = connectionEntity.getConnectionName();
        if (!connectionsReaderSqliteRepository.doesConnectionNameExist(connectionName, connectionEntity.getConnectionUuid())) return;
        throw ConnectionsException.conflictCustom(__(ConnectionsMessageEnum.CONNECTION_NAME_X_ALREADY_EXISTS, connectionName));
    }

    /**
     * SQLite local con una carpeta en Fichero: se crea dentro un .sqlite vacio y la conexion apunta a el (asi se puede
     * empezar a crear tablas sin tener el fichero). Una ruta que no es ni carpeta ni fichero no se guarda: la UI ofrece
     * crear el fichero vacio (CreateSqliteFileService) y vuelve a guardar. Con la casilla SSH la ruta es la del servidor:
     * no se mira en este disco.
     * @throws SqliteFileNotFoundException si la ruta no es una carpeta ni un fichero que exista
     * @throws IOException si no se puede crear el .sqlite vacio
     */
    private void loadSqliteFileIfFolder() throws IOException {
        if (!DbEngineEnum.SQLITE.equals(connectionEntity.getDbEngine()) || connectionEntity.isHttpEnabled()) return;
        if (connectionEntity.isSqliteOverSsh()) return;
        String sqlitePath = sqliteFilesWriterDiskRepository.createEmptyFileIfFolder(
            connectionEntity.getDatabaseName(), connectionEntity.getConnectionName()
        );
        if (!sqliteFilesReaderDiskRepository.isFile(sqlitePath)) {
            throw SqliteFileNotFoundException.notFoundCustom(__(ConnectionsMessageEnum.SQLITE_FILE_X_NOT_FOUND, sqlitePath), sqlitePath);
        }
        if (sqlitePath.equals(connectionEntity.getDatabaseName())) return;
        connectionEntity = ConnectionEntity.fromPrimitives(Primitives.merge(
            connectionEntity.toPrimitivesWithPassword(), Primitives.of(ConnectionsKeyEnum.DATABASE_NAME, sqlitePath)
        ));
    }

    /**
     * Las claves ssh_* y http_* de la entidad, tal como vienen del formulario (en un alta no hay secretos guardados).
     */
    private Map<String, Object> getTunnelPrimitives() {
        return Primitives.of(
            ConnectionsKeyEnum.SSH_ENABLED, createConnectionDto.isSshEnabled(),
            ConnectionsKeyEnum.SSH_HOST, createConnectionDto.getSshHost(),
            ConnectionsKeyEnum.SSH_PORT, createConnectionDto.getSshPort(),
            ConnectionsKeyEnum.SSH_USER, createConnectionDto.getSshUser(),
            ConnectionsKeyEnum.SSH_PASSWORD, createConnectionDto.getSshPassword(),
            ConnectionsKeyEnum.SSH_PRIVATE_KEY_PATH, createConnectionDto.getSshPrivateKeyPath(),
            ConnectionsKeyEnum.SSH_PASSPHRASE, createConnectionDto.getSshPassphrase(),
            ConnectionsKeyEnum.HTTP_ENABLED, createConnectionDto.isHttpEnabled(),
            ConnectionsKeyEnum.HTTP_URL, createConnectionDto.getHttpUrl(),
            ConnectionsKeyEnum.HTTP_TIMEOUT_S, createConnectionDto.getHttpTimeoutS()
        );
    }
}
