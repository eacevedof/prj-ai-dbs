package modules.connections.application.renameconnection;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.date.DateTimer;
import modules.shared.domain.exceptions.FieldsException;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.domain.services.ConnectionFieldsValidator;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.infrastructure.repositories.ConnectionsWriterSqliteRepository;
import modules.connections.domain.exceptions.ConnectionsException;

/**
 * "Renombrar" del menu de la conexion en el panel: solo cambia el nombre (el resto, tal cual esta guardado).
 */
public final class RenameConnectionService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ConnectionsWriterSqliteRepository connectionsWriterSqliteRepository;
    private final ConnectionFieldsValidator connectionFieldsValidator;
    private final DateTimer dateTimer;

    private RenameConnectionDto renameConnectionDto;

    private RenameConnectionService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.connectionsWriterSqliteRepository = ConnectionsWriterSqliteRepository.getInstance();
        this.connectionFieldsValidator = ConnectionFieldsValidator.getInstance();
        this.dateTimer = DateTimer.getInstance();
    }

    public static RenameConnectionService getInstance() {
        return new RenameConnectionService();
    }

    /**
     * @throws FieldsException
     * @throws ConnectionsException
     */
    public RenameConnectionResultDto invoke(RenameConnectionDto renameConnectionDto) {
        this.renameConnectionDto = renameConnectionDto;
        failIfWrongInput();

        ConnectionEntity savedConnectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(renameConnectionDto.getConnectionUuid());
        if (savedConnectionEntity == null) {
            throw ConnectionsException.notFoundCustom(__(ConnectionsMessageEnum.CONNECTION_X_NOT_FOUND, renameConnectionDto.getConnectionUuid()));
        }
        ConnectionEntity connectionEntity = ConnectionEntity.fromPrimitives(Primitives.merge(savedConnectionEntity.toPrimitivesWithPassword(), Primitives.of(
            ConnectionsKeyEnum.CONNECTION_NAME, renameConnectionDto.getConnectionName(),
            ConnectionsKeyEnum.UPDATED_AT, dateTimer.getNowDt()
        )));
        connectionFieldsValidator.failIfWrongFields(connectionEntity);
        failIfNameExists(connectionEntity);

        connectionsWriterSqliteRepository.updateConnectionById(connectionEntity);
        ConnectionEntity renamedConnectionEntity = connectionsReaderSqliteRepository.getConnectionById(connectionEntity.getId());
        return RenameConnectionResultDto.fromPrimitives(Primitives.of("connection", renamedConnectionEntity.toPrimitives()));
    }

    /**
     * @throws ConnectionsException 409 si otra conexion ya se llama asi
     */
    private void failIfNameExists(ConnectionEntity connectionEntity) {
        String connectionName = connectionEntity.getConnectionName();
        if (!connectionsReaderSqliteRepository.doesConnectionNameExist(connectionName, connectionEntity.getConnectionUuid())) return;
        throw ConnectionsException.conflictCustom(__(ConnectionsMessageEnum.CONNECTION_NAME_X_ALREADY_EXISTS, connectionName));
    }

    /**
     * @throws ConnectionsException
     */
    private void failIfWrongInput() {
        if (renameConnectionDto.getConnectionUuid().isEmpty()) {
            throw ConnectionsException.badRequestCustom(__(ConnectionsMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
    }
}
