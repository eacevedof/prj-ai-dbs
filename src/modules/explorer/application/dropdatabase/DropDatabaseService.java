package modules.explorer.application.dropdatabase;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.DatabaseDropSqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Eliminar BD" del arbol: borra la BD (el esquema en PostgreSQL) con todo lo que tiene. Nunca una BD de sistema; en
 * una conexion de produccion pide confirmacion (428) antes de tocar nada. Queda en el historial.
 */
public final class DropDatabaseService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private DropDatabaseDto dropDatabaseDto;

    private DropDatabaseService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static DropDatabaseService getInstance() {
        return new DropDatabaseService();
    }

    /**
     * @throws ExplorerException si falta un campo, es una BD de sistema o el motor no borra BDs
     * @throws SQLException si el servidor rechaza el DROP: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DropDatabaseResultDto invoke(DropDatabaseDto dropDatabaseDto) throws SQLException {
        this.dropDatabaseDto = dropDatabaseDto;
        failIfWrongInput();
        String dbEngine = targetSessionFactory.getDbEngine(dropDatabaseDto.getConnectionUuid());
        DatabaseDropSqlBuilder databaseDropSqlBuilder = DatabaseDropSqlBuilder.getInstance(dbEngine);
        if (!databaseDropSqlBuilder.isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.DROP_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        if (SystemDatabaseDetector.getInstance(dbEngine).isSystemDatabase(dropDatabaseDto.getDatabaseName())) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.SYSTEM_DATABASE_X_NOT_DROPPABLE, dropDatabaseDto.getDatabaseName()));
        }
        productionChangeChecker.failIfProductionNotConfirmed(
            dropDatabaseDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(dropDatabaseDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_DROP_DATABASE_X, dropDatabaseDto.getDatabaseName()
        );

        List<String> dropStatements = databaseDropSqlBuilder.getDropStatements(dropDatabaseDto.getDatabaseName());
        String dropSql = String.join(";\n", dropStatements);
        QueryHistoryTracer.getInstance(dropDatabaseDto.getConnectionUuid(), dropDatabaseDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(dropDatabaseDto.getConnectionUuid(), dropDatabaseDto.getSessionKey())
                .executeStatements(dropStatements);
            return null;
        });
        return DropDatabaseResultDto.fromPrimitives(Primitives.of(
            "databaseName", dropDatabaseDto.getDatabaseName(),
            "dropSql", dropSql
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (dropDatabaseDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (dropDatabaseDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (dropDatabaseDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
    }
}
