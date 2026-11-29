package modules.query.application.gettableeditability;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;

import modules.query.domain.enums.QueryMessageEnum;
import modules.query.domain.services.TableEditabilityChecker;
import modules.query.domain.exceptions.QueryException;

/**
 * Feature 6: si el resultado de un SELECT de una sola tabla se puede editar. Lee las columnas de la tabla (clave
 * primaria, tipos) en la sesion de editar de la pestaña y decide con TableEditabilityChecker.
 */
public final class GetTableEditabilityService {

    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final TableEditabilityChecker tableEditabilityChecker;
    private GetTableEditabilityDto getTableEditabilityDto;

    private GetTableEditabilityService() {
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.tableEditabilityChecker = TableEditabilityChecker.getInstance();
    }

    public static GetTableEditabilityService getInstance() {
        return new GetTableEditabilityService();
    }

    /**
     * @throws QueryException
     * @throws SQLException si no se pueden leer las columnas: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public GetTableEditabilityResultDto invoke(GetTableEditabilityDto getTableEditabilityDto) throws SQLException {
        this.getTableEditabilityDto = getTableEditabilityDto;
        failIfWrongInput();
        List<Map<String, Object>> tableColumns = explorerReaderRepositoryFactory.getRepository(
            getTableEditabilityDto.getConnectionUuid(), getTableEditabilityDto.getSessionKey()
        ).getTableColumns(getTableEditabilityDto.getDatabaseName(), getTableEditabilityDto.getTableName());
        return GetTableEditabilityResultDto.fromPrimitives(Primitives.of(
            "editability", tableEditabilityChecker.getTableEditability(getTableEditabilityDto.getColumnNames(), tableColumns).toPrimitives()
        ));
    }

    /**
     * @throws QueryException
     */
    private void failIfWrongInput() {
        if (getTableEditabilityDto.getConnectionUuid().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (getTableEditabilityDto.getSessionKey().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (getTableEditabilityDto.getDatabaseName().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (getTableEditabilityDto.getTableName().isEmpty()) {
            throw QueryException.badRequestCustom(__(QueryMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
    }
}
