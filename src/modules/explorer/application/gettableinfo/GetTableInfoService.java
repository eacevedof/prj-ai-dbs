package modules.explorer.application.gettableinfo;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.repositories.AbstractExplorerReaderRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * La pestaña Info de una tabla o vista (feature 10): su DDL, sus indices y su tamaño.
 */
public final class GetTableInfoService {

    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private GetTableInfoDto getTableInfoDto;

    private GetTableInfoService() {
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
    }

    public static GetTableInfoService getInstance() {
        return new GetTableInfoService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public GetTableInfoResultDto invoke(GetTableInfoDto getTableInfoDto) throws SQLException {
        this.getTableInfoDto = getTableInfoDto;
        return QueryHistoryTracer.getInstance(getTableInfoDto.getConnectionUuid(), getTableInfoDto.getDatabaseName()).getTraced(this::getResult);
    }

    private GetTableInfoResultDto getResult() throws SQLException {
        failIfWrongInput();

        String databaseName = getTableInfoDto.getDatabaseName();
        String tableName = getTableInfoDto.getTableName();
        AbstractExplorerReaderRepository explorerReaderRepository = explorerReaderRepositoryFactory.getRepository(
            getTableInfoDto.getConnectionUuid(), getTableInfoDto.getSessionKey()
        );
        Map<String, Object> status = explorerReaderRepository.getTableStatus(databaseName, tableName);
        boolean isView = getTrimmedString(status.get(ExplorerKeyEnum.TABLE_TYPE)).contains(ExplorerKeyEnum.TABLE_TYPE_VIEW);
        return GetTableInfoResultDto.fromPrimitives(Primitives.of(
            "databaseName", databaseName,
            "tableName", tableName,
            "isView", isView,
            "createStatement", isView ? explorerReaderRepository.getViewCreateStatement(databaseName, tableName) : explorerReaderRepository.getTableCreateStatement(databaseName, tableName),
            "indexes", isView ? List.of() : explorerReaderRepository.getIndexes(databaseName, tableName),
            "status", status
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (getTableInfoDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (getTableInfoDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (getTableInfoDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (getTableInfoDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
    }
}
