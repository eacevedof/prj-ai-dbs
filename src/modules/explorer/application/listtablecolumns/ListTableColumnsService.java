package modules.explorer.application.listtablecolumns;

import java.sql.SQLException;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.repositories.AbstractExplorerReaderRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Las columnas de una tabla o vista: lo que se ve al desplegarla en el arbol.
 */
public final class ListTableColumnsService {

    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private ListTableColumnsDto listTableColumnsDto;

    private ListTableColumnsService() {
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
    }

    public static ListTableColumnsService getInstance() {
        return new ListTableColumnsService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ListTableColumnsResultDto invoke(ListTableColumnsDto listTableColumnsDto) throws SQLException {
        this.listTableColumnsDto = listTableColumnsDto;
        return QueryHistoryTracer.getInstance(listTableColumnsDto.getConnectionUuid(), listTableColumnsDto.getDatabaseName()).getTraced(this::getResult);
    }

    private ListTableColumnsResultDto getResult() throws SQLException {
        failIfWrongInput();

        String databaseName = listTableColumnsDto.getDatabaseName();
        String tableName = listTableColumnsDto.getTableName();
        AbstractExplorerReaderRepository explorerReaderRepository = explorerReaderRepositoryFactory.getRepository(
            listTableColumnsDto.getConnectionUuid(), listTableColumnsDto.getSessionKey()
        );
        return ListTableColumnsResultDto.fromPrimitives(Primitives.of(
            "columns", explorerReaderRepository.getTableColumns(databaseName, tableName)
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (listTableColumnsDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (listTableColumnsDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (listTableColumnsDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (listTableColumnsDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
    }
}
