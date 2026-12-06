package modules.connections.application.updateconnection;

import java.io.IOException;
import java.util.Map;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import modules.shared.domain.exceptions.FieldsException;

import static core.config.Global.__;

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
 * Sirve tambien para renombrar: el nombre es un campo mas. La password solo cambia si isPasswordChanged.
 */
public final class UpdateConnectionService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ConnectionsWriterSqliteRepository connectionsWriterSqliteRepository;
    private final SqliteFilesReaderDiskRepository sqliteFilesReaderDiskRepository;
    private final SqliteFilesWriterDiskRepository sqliteFilesWriterDiskRepository;
    private final ConnectionDefaultsResolver connectionDefaultsResolver;
    private final ConnectionFieldsValidator connectionFieldsValidator;
    private final DateTimer dateTimer;

    private UpdateConnectionDto updateConnectionDto;
    private ConnectionEntity connectionEntity;

    private UpdateConnectionService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.connectionsWriterSqliteRepository = ConnectionsWriterSqliteRepository.getInstance();
        this.sqliteFilesReaderDiskRepository = SqliteFilesReaderDiskRepository.getInstance();
        this.sqliteFilesWriterDiskRepository = SqliteFilesWriterDiskRepository.getInstance();
        this.connectionDefaultsResolver = ConnectionDefaultsResolver.getInstance();
        this.connectionFieldsValidator = ConnectionFieldsValidator.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static UpdateConnectionService getInstance() {
        return new UpdateConnectionService();
    }

    /**
     * @throws FieldsException
     * @throws ConnectionsException
     * @throws SqliteFileNotFoundException si el .sqlite de un SQLite local no existe
     * @throws IOException si no se puede crear el .sqlite vacio de una carpeta
     */
    public UpdateConnectionResultDto invoke(UpdateConnectionDto updateConnectionDto) throws IOException {
        this.updateConnectionDto = updateConnectionDto;
        failIfWrongInput();

        ConnectionEntity savedConnectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(updateConnectionDto.getConnectionUuid());
        if (savedConnectionEntity == null) {
            throw ConnectionsException.notFoundCustom(__(ConnectionsMessageEnum.CONNECTION_X_NOT_FOUND, updateConnectionDto.getConnectionUuid()));
        }

        String dbEngine = updateConnectionDto.getDbEngine();
        int port = updateConnectionDto.getPort();
        connectionEntity = ConnectionEntity.fromPrimitives(Primitives.merge(savedConnectionEntity.toPrimitivesWithPassword(), Primitives.of(
            ConnectionsKeyEnum.CONNECTION_NAME, updateConnectionDto.getConnectionName(),
            ConnectionsKeyEnum.DB_ENGINE, connectionDefaultsResolver.getDbEngine(dbEngine),
            ConnectionsKeyEnum.HOST, updateConnectionDto.getHost(),
            ConnectionsKeyEnum.PORT, connectionDefaultsResolver.getPort(dbEngine, port),
            ConnectionsKeyEnum.USER_NAME, updateConnectionDto.getUserName(),
            ConnectionsKeyEnum.USER_PASSWORD, updateConnectionDto.isPasswordChanged()
                ? updateConnectionDto.getUserPassword()
                : savedConnectionEntity.getUserPassword(),
            ConnectionsKeyEnum.DATABASE_NAME, updateConnectionDto.getDatabaseName(),
            ConnectionsKeyEnum.COLOR_HEX, updateConnectionDto.getColorHex(),
            ConnectionsKeyEnum.IS_PRODUCTION, updateConnectionDto.isProduction(),
            ConnectionsKeyEnum.UPDATED_AT, dateTimer.getNowDt()
        ), getTunnelPrimitives(savedConnectionEntity)));

        connectionFieldsValidator.failIfWrongFields(connectionEntity);
        failIfNameExists();
        loadSqliteFileIfFolder();

        updateConnectionAndChangedSecrets();
        ConnectionEntity updatedConnectionEntity = connectionsReaderSqliteRepository.getConnectionById(connectionEntity.getId());
        return UpdateConnectionResultDto.fromPrimitives(Primitives.of(
            "connection", updatedConnectionEntity.toPrimitives()
        ));
    }

    /**
     * Los campos y solo los secretos que se tocaron en el dialogo, en una transaccion: uno guardado que no se pudo
     * descifrar (BD de otro PC) llega vacio y, si no se reescribe, se queda cifrado como estaba en vez de perderse al
     * editar otro campo.
     */
    private void updateConnectionAndChangedSecrets() {
        connectionsWriterSqliteRepository.updateConnectionAndChangedSecretsById(
            connectionEntity,
            updateConnectionDto.isPasswordChanged(),
            updateConnectionDto.isSshSecretsChanged(),
            updateConnectionDto.isHttpUrlChanged()
        );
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
     * SQLite local con una carpeta en Fichero: se crea dentro un .sqlite vacio y la conexion apunta a el. Una ruta que
     * no es ni carpeta ni fichero no se guarda: la UI ofrece crear el fichero vacio y vuelve a guardar. Con la casilla
     * SSH la ruta es la del servidor: no se mira en este disco.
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
     * @throws ConnectionsException
     */
    private void failIfWrongInput() {
        if (updateConnectionDto.getConnectionUuid().isEmpty()) {
            throw ConnectionsException.badRequestCustom(__(ConnectionsMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
    }

    /**
     * Las claves ssh_* y http_* de la entidad. Como la password de la BD, los secretos no se muestran en edicion y
     * solo cambian si se tocan: password y passphrase SSH (isSshSecretsChanged) y la URL del tunel HTTP, que lleva el
     * token (isHttpUrlChanged). savedConnectionEntity: la guardada o null (prueba de una conexion sin guardar).
     */
    private Map<String, Object> getTunnelPrimitives(ConnectionEntity savedConnectionEntity) {
        boolean isKeepingSavedSecrets = savedConnectionEntity != null && !updateConnectionDto.isSshSecretsChanged();
        boolean isKeepingSavedHttpUrl = savedConnectionEntity != null && !updateConnectionDto.isHttpUrlChanged();
        return Primitives.of(
            ConnectionsKeyEnum.SSH_ENABLED, updateConnectionDto.isSshEnabled(),
            ConnectionsKeyEnum.SSH_HOST, updateConnectionDto.getSshHost(),
            ConnectionsKeyEnum.SSH_PORT, updateConnectionDto.getSshPort(),
            ConnectionsKeyEnum.SSH_USER, updateConnectionDto.getSshUser(),
            ConnectionsKeyEnum.SSH_PASSWORD, isKeepingSavedSecrets ? savedConnectionEntity.getSshPassword() : updateConnectionDto.getSshPassword(),
            ConnectionsKeyEnum.SSH_PRIVATE_KEY_PATH, updateConnectionDto.getSshPrivateKeyPath(),
            ConnectionsKeyEnum.SSH_PASSPHRASE, isKeepingSavedSecrets ? savedConnectionEntity.getSshPassphrase() : updateConnectionDto.getSshPassphrase(),
            ConnectionsKeyEnum.HTTP_ENABLED, updateConnectionDto.isHttpEnabled(),
            ConnectionsKeyEnum.HTTP_URL, isKeepingSavedHttpUrl ? savedConnectionEntity.getHttpUrl() : updateConnectionDto.getHttpUrl(),
            ConnectionsKeyEnum.HTTP_TIMEOUT_S, updateConnectionDto.getHttpTimeoutS()
        );
    }
}
