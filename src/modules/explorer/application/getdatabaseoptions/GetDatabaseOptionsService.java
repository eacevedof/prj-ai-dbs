package modules.explorer.application.getdatabaseoptions;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.infrastructure.factories.DatabaseOptionsReaderRepositoryFactory;
import modules.explorer.infrastructure.repositories.InterfaceDatabaseOptionsReaderRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Lo que abre el "Alter Database": las opciones de la BD y lo que se puede elegir en cada motor (MySQL/MariaDB juegos de
 * caracteres con sus cotejamientos; PostgreSQL los roles que pueden ser propietarios; SQL Server sus cotejamientos).
 */
public final class GetDatabaseOptionsService {

    private final TargetSessionFactory targetSessionFactory;
    private final DatabaseOptionsReaderRepositoryFactory databaseOptionsReaderRepositoryFactory;
    private GetDatabaseOptionsDto getDatabaseOptionsDto;

    private GetDatabaseOptionsService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.databaseOptionsReaderRepositoryFactory = DatabaseOptionsReaderRepositoryFactory.getInstance();
    }

    public static GetDatabaseOptionsService getInstance() {
        return new GetDatabaseOptionsService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public GetDatabaseOptionsResultDto invoke(GetDatabaseOptionsDto getDatabaseOptionsDto) throws SQLException {
        this.getDatabaseOptionsDto = getDatabaseOptionsDto;
        return QueryHistoryTracer.getInstance(getDatabaseOptionsDto.getConnectionUuid(), getDatabaseOptionsDto.getDatabaseName()).getTraced(this::getDatabaseOptionsResultDto);
    }

    private GetDatabaseOptionsResultDto getDatabaseOptionsResultDto() throws SQLException {
        failIfWrongInput();
        String dbEngine = targetSessionFactory.getDbEngine(getDatabaseOptionsDto.getConnectionUuid());
        if (!DatabaseAlterSqlBuilder.getInstance(dbEngine).isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.ALTER_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        InterfaceDatabaseOptionsReaderRepository interfaceDatabaseOptionsReaderRepository = databaseOptionsReaderRepositoryFactory.getRepository(
            dbEngine, getDatabaseOptionsDto.getConnectionUuid(), getDatabaseOptionsDto.getSessionKey()
        );
        DatabaseOptionsEntity databaseOptionsEntity = tryToGetDatabaseOptionsOrFail(interfaceDatabaseOptionsReaderRepository.getDatabaseOptions(getDatabaseOptionsDto.getDatabaseName()));
        Map<String, Object> resultPrimitives = new LinkedHashMap<>();
        resultPrimitives.put(ExplorerKeyEnum.DATABASE_OPTIONS, databaseOptionsEntity.toPrimitives());
        resultPrimitives.putAll(interfaceDatabaseOptionsReaderRepository.getDatabaseOptionsChoices());
        return GetDatabaseOptionsResultDto.fromPrimitives(resultPrimitives);
    }

    /**
     * @throws ExplorerException 404 si la BD no existe
     */
    private DatabaseOptionsEntity tryToGetDatabaseOptionsOrFail(DatabaseOptionsEntity databaseOptionsEntity) {
        if (databaseOptionsEntity == null) {
            throw ExplorerException.notFoundCustom(__(ExplorerMessageEnum.DATABASE_X_NOT_FOUND, getDatabaseOptionsDto.getDatabaseName()));
        }
        return databaseOptionsEntity;
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (getDatabaseOptionsDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.CONNECTION_UUID));
        }
        if (getDatabaseOptionsDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.SESSION_KEY));
        }
        if (getDatabaseOptionsDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.DB_NAME));
        }
    }
}
