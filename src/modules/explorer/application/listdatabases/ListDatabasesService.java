package modules.explorer.application.listdatabases;

import java.sql.SQLException;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.repositories.AbstractExplorerReaderRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Las BD del servidor que ve el usuario: el primer nivel del arbol. Hace red: la UI lo llama fuera del hilo de JavaFX.
 */
public final class ListDatabasesService {

    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private ListDatabasesDto listDatabasesDto;

    private ListDatabasesService() {
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
    }

    public static ListDatabasesService getInstance() {
        return new ListDatabasesService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ListDatabasesResultDto invoke(ListDatabasesDto listDatabasesDto) throws SQLException {
        this.listDatabasesDto = listDatabasesDto;
        return QueryHistoryTracer.getInstance(listDatabasesDto.getConnectionUuid(), "").getTraced(this::getResult);
    }

    private ListDatabasesResultDto getResult() throws SQLException {
        failIfWrongInput();

        AbstractExplorerReaderRepository explorerReaderRepository = explorerReaderRepositoryFactory.getRepository(
            listDatabasesDto.getConnectionUuid(), listDatabasesDto.getSessionKey()
        );
        return ListDatabasesResultDto.fromPrimitives(Primitives.of(
            "databaseNames", explorerReaderRepository.getDatabaseNames()
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (listDatabasesDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (listDatabasesDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
