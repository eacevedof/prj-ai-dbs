package modules.explorer.application.emptydatabase;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.DatabaseEmptySqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.infrastructure.repositories.ExplorerWriterJdbcRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Vaciar BD" del arbol: borra todas las vistas y tablas de la BD (el esquema en PostgreSQL) con sus datos y deja la BD.
 * Nunca una BD de sistema; en una conexion de produccion pide confirmacion (428) antes de tocar nada. Queda en el
 * historial.
 */
public final class EmptyDatabaseService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private EmptyDatabaseDto emptyDatabaseDto;

    private EmptyDatabaseService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static EmptyDatabaseService getInstance() {
        return new EmptyDatabaseService();
    }

    /**
     * @throws ExplorerException si falta un campo o es una BD de sistema
     * @throws SQLException si el servidor rechaza un DROP: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public EmptyDatabaseResultDto invoke(EmptyDatabaseDto emptyDatabaseDto) throws SQLException {
        this.emptyDatabaseDto = emptyDatabaseDto;
        failIfWrongInput();
        String databaseName = emptyDatabaseDto.getDatabaseName();
        String dbEngine = targetSessionFactory.getDbEngine(emptyDatabaseDto.getConnectionUuid());
        if (SystemDatabaseDetector.getInstance(dbEngine).isSystemDatabase(databaseName)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.SYSTEM_DATABASE_X_NOT_EMPTIABLE, databaseName));
        }
        productionChangeChecker.failIfProductionNotConfirmed(
            emptyDatabaseDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(emptyDatabaseDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_EMPTY_DATABASE_X, databaseName
        );

        return QueryHistoryTracer.getInstance(emptyDatabaseDto.getConnectionUuid(), databaseName).getTraced(() -> getEmptiedResultDto(dbEngine));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (emptyDatabaseDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.CONNECTION_UUID));
        }
        if (emptyDatabaseDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.SESSION_KEY));
        }
        if (emptyDatabaseDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.DB_NAME));
        }
    }

    /**
     * Lo que deja la sesion como estaba (en MySQL/MariaDB, volver a encender FOREIGN_KEY_CHECKS) se lanza siempre al
     * final, tambien si un DROP falla (si ademas fallara esa restauracion, el error que sube es el suyo).
     */
    private EmptyDatabaseResultDto getEmptiedResultDto(String dbEngine) throws SQLException {
        String databaseName = emptyDatabaseDto.getDatabaseName();
        Map<String, Object> tablesAndViews = explorerReaderRepositoryFactory
            .getRepository(emptyDatabaseDto.getConnectionUuid(), emptyDatabaseDto.getSessionKey())
            .getTablesAndViews(databaseName);
        List<String> tableNames = getNames(tablesAndViews.get(ExplorerKeyEnum.TABLES));
        List<String> viewNames = getNames(tablesAndViews.get(ExplorerKeyEnum.VIEWS));
        List<String> foreignTableNames = getNames(tablesAndViews.get(ExplorerKeyEnum.FOREIGN_TABLES));
        List<String> materializedViewNames = getNames(tablesAndViews.get(ExplorerKeyEnum.MATERIALIZED_VIEWS));
        DatabaseEmptySqlBuilder databaseEmptySqlBuilder = DatabaseEmptySqlBuilder.getInstance(dbEngine);
        List<String> emptyStatements = databaseEmptySqlBuilder.getEmptyStatements(
            databaseName, tableNames, viewNames, foreignTableNames, materializedViewNames
        );
        List<String> restoreStatements = databaseEmptySqlBuilder.getRestoreStatements(tableNames, viewNames);
        ExplorerWriterJdbcRepository explorerWriterJdbcRepository = explorerWriterRepositoryFactory
            .getRepository(emptyDatabaseDto.getConnectionUuid(), emptyDatabaseDto.getSessionKey());
        try {
            explorerWriterJdbcRepository.executeStatements(emptyStatements);
        }
        finally {
            explorerWriterJdbcRepository.executeStatements(restoreStatements);
        }
        List<String> allStatements = new ArrayList<>(emptyStatements);
        allStatements.addAll(restoreStatements);
        return EmptyDatabaseResultDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.DROPPED_TABLES, tableNames.size(),
            ExplorerKeyEnum.DROPPED_VIEWS, viewNames.size(),
            ExplorerKeyEnum.EMPTY_SQL, String.join(SqlDialect.STATEMENTS_SEPARATOR, allStatements)
        ));
    }

    private List<String> getNames(Object rawTableOrViewNames) {
        List<String> names = new ArrayList<>();
        if (!(rawTableOrViewNames instanceof List<?> rawNameList)) return names;
        for (Object rawName : rawNameList) names.add(getTrimmedString(rawName));
        return names;
    }
}
