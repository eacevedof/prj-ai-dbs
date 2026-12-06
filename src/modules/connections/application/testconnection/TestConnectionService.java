package modules.connections.application.testconnection;

import java.sql.SQLException;
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.domain.exceptions.FieldsException;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.domain.services.ConnectionDefaultsResolver;
import modules.connections.domain.services.ConnectionFieldsValidator;
import modules.connections.infrastructure.factories.TargetDbReaderRepositoryFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.infrastructure.repositories.SqliteFilesReaderDiskRepository;
import modules.connections.domain.exceptions.ConnectionsException;

/**
 * Prueba los datos del formulario contra el servidor, esten guardados o no. Si la conexion ya existe y la password
 * no se ha tocado, usa la guardada. Hace red: la UI lo llama fuera del hilo de JavaFX.
 */
public final class TestConnectionService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final SqliteFilesReaderDiskRepository sqliteFilesReaderDiskRepository;
    private final TargetDbReaderRepositoryFactory targetDbReaderRepositoryFactory;
    private final ConnectionDefaultsResolver connectionDefaultsResolver;
    private final ConnectionFieldsValidator connectionFieldsValidator;

    private TestConnectionDto testConnectionDto;
    private ConnectionEntity connectionEntity;

    private TestConnectionService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.sqliteFilesReaderDiskRepository = SqliteFilesReaderDiskRepository.getInstance();
        this.targetDbReaderRepositoryFactory = TargetDbReaderRepositoryFactory.getInstance();
        this.connectionDefaultsResolver = ConnectionDefaultsResolver.getInstance();
        this.connectionFieldsValidator = ConnectionFieldsValidator.getInstance();
    }

    public static TestConnectionService getInstance() {
        return new TestConnectionService();
    }

    /**
     * @throws FieldsException
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws ConnectionsException
     * @throws modules.connections.domain.exceptions.SqliteFileNotFoundException si el fichero de un SQLite local no existe (la UI ofrece crearlo)
     */
    public TestConnectionResultDto invoke(TestConnectionDto testConnectionDto) throws SQLException {
        this.testConnectionDto = testConnectionDto;
        String dbEngine = testConnectionDto.getDbEngine();
        int port = testConnectionDto.getPort();
        connectionEntity = ConnectionEntity.fromPrimitives(Primitives.merge(Primitives.of(
            ConnectionsKeyEnum.CONNECTION_NAME, testConnectionDto.getConnectionName(),
            ConnectionsKeyEnum.DB_ENGINE, connectionDefaultsResolver.getDbEngine(dbEngine),
            ConnectionsKeyEnum.HOST, testConnectionDto.getHost(),
            ConnectionsKeyEnum.PORT, connectionDefaultsResolver.getPort(dbEngine, port),
            ConnectionsKeyEnum.USER_NAME, testConnectionDto.getUserName(),
            ConnectionsKeyEnum.USER_PASSWORD, getPassword(),
            ConnectionsKeyEnum.DATABASE_NAME, testConnectionDto.getDatabaseName()
        ), getTunnelPrimitives(getSavedConnection())));

        connectionFieldsValidator.failIfWrongFields(connectionEntity);

        // SQLite local con una carpeta: no hay fichero que probar todavia; se crea al guardar (CreateConnectionService)
        if (isLocalSqliteFolder()) {
            return TestConnectionResultDto.fromPrimitives(Primitives.of(
                "serverVersion", "",
                "message", __(ConnectionsMessageEnum.SQLITE_FOLDER_X_NEW_FILE_ON_SAVE, connectionEntity.getDatabaseName())
            ));
        }
        String connectionName = connectionEntity.getConnectionName();
        String serverVersion = targetDbReaderRepositoryFactory.getRepository(connectionEntity).getServerVersion(connectionEntity);
        return TestConnectionResultDto.fromPrimitives(Primitives.of(
            "serverVersion", serverVersion,
            "message", __(ConnectionsMessageEnum.CONNECTION_X_OK_SERVER_X, connectionName, serverVersion)
        ));
    }

    private boolean isLocalSqliteFolder() {
        if (!DbEngineEnum.SQLITE.equals(connectionEntity.getDbEngine()) || connectionEntity.isHttpEnabled()) return false;
        if (connectionEntity.isSqliteOverSsh()) return false;
        return sqliteFilesReaderDiskRepository.isFolder(connectionEntity.getDatabaseName());
    }

    /**
     * La conexion guardada que se esta editando (de ella salen los secretos SSH no tocados); null en un alta.
     */
    private ConnectionEntity getSavedConnection() {
        if (testConnectionDto.getConnectionUuid().isEmpty()) return null;
        return connectionsReaderSqliteRepository.getConnectionByUuid(testConnectionDto.getConnectionUuid());
    }

    private String getPassword() {
        if (testConnectionDto.isPasswordChanged() || testConnectionDto.getConnectionUuid().isEmpty()) {
            return testConnectionDto.getUserPassword();
        }
        ConnectionEntity savedConnectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(testConnectionDto.getConnectionUuid());
        return savedConnectionEntity == null ? testConnectionDto.getUserPassword() : savedConnectionEntity.getUserPassword();
    }

    /**
     * Las claves ssh_* y http_* de la entidad. Como la password de la BD, los secretos no se muestran en edicion y
     * solo cambian si se tocan: password y passphrase SSH (isSshSecretsChanged) y la URL del tunel HTTP, que lleva el
     * token (isHttpUrlChanged). savedConnectionEntity: la guardada o null (prueba de una conexion sin guardar).
     */
    private Map<String, Object> getTunnelPrimitives(ConnectionEntity savedConnectionEntity) {
        boolean isKeepingSavedSecrets = savedConnectionEntity != null && !testConnectionDto.isSshSecretsChanged();
        boolean isKeepingSavedHttpUrl = savedConnectionEntity != null && !testConnectionDto.isHttpUrlChanged();
        return Primitives.of(
            ConnectionsKeyEnum.SSH_ENABLED, testConnectionDto.isSshEnabled(),
            ConnectionsKeyEnum.SSH_HOST, testConnectionDto.getSshHost(),
            ConnectionsKeyEnum.SSH_PORT, testConnectionDto.getSshPort(),
            ConnectionsKeyEnum.SSH_USER, testConnectionDto.getSshUser(),
            ConnectionsKeyEnum.SSH_PASSWORD, isKeepingSavedSecrets ? savedConnectionEntity.getSshPassword() : testConnectionDto.getSshPassword(),
            ConnectionsKeyEnum.SSH_PRIVATE_KEY_PATH, testConnectionDto.getSshPrivateKeyPath(),
            ConnectionsKeyEnum.SSH_PASSPHRASE, isKeepingSavedSecrets ? savedConnectionEntity.getSshPassphrase() : testConnectionDto.getSshPassphrase(),
            ConnectionsKeyEnum.HTTP_ENABLED, testConnectionDto.isHttpEnabled(),
            ConnectionsKeyEnum.HTTP_URL, isKeepingSavedHttpUrl ? savedConnectionEntity.getHttpUrl() : testConnectionDto.getHttpUrl(),
            ConnectionsKeyEnum.HTTP_TIMEOUT_S, testConnectionDto.getHttpTimeoutS()
        );
    }
}
