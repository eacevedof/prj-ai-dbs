package modules.connections.application.getconnection;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;
import modules.connections.domain.exceptions.ConnectionsException;

public final class GetConnectionService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;

    private GetConnectionDto getConnectionDto;

    private GetConnectionService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
    }

    public static GetConnectionService getInstance() {
        return new GetConnectionService();
    }

    /**
     * @throws ConnectionsException
     */
    public GetConnectionResultDto invoke(GetConnectionDto getConnectionDto) {
        this.getConnectionDto = getConnectionDto;
        failIfWrongInput();

        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(getConnectionDto.getConnectionUuid());
        if (connectionEntity == null) {
            throw ConnectionsException.notFoundCustom(__(ConnectionsMessageEnum.CONNECTION_X_NOT_FOUND, getConnectionDto.getConnectionUuid()));
        }
        return GetConnectionResultDto.fromPrimitives(Primitives.of("connection", connectionEntity.toPrimitives()));
    }

    /**
     * @throws ConnectionsException
     */
    private void failIfWrongInput() {
        if (getConnectionDto.getConnectionUuid().isEmpty()) {
            throw ConnectionsException.badRequestCustom(__(ConnectionsMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
    }
}
