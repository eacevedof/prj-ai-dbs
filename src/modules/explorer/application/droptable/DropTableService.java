package modules.explorer.application.droptable;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.domain.services.TableDropSqlBuilder;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Eliminar tabla" del arbol: DROP TABLE de la tabla con sus datos. En una conexion de produccion pide confirmacion
 * (428) antes de tocar nada.
 */
public final class DropTableService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private DropTableDto dropTableDto;

    private DropTableService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static DropTableService getInstance() {
        return new DropTableService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla (la tabla no existe, una FK la referencia...): sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DropTableResultDto invoke(DropTableDto dropTableDto) throws SQLException {
        this.dropTableDto = dropTableDto;
        failIfWrongInput();
        productionChangeChecker.failIfProductionNotConfirmed(
            dropTableDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(dropTableDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_DROP_X, dropTableDto.getTableName()
        );

        String dbEngine = targetSessionFactory.getDbEngine(dropTableDto.getConnectionUuid());
        String dropSql = TableDropSqlBuilder.getInstance(dbEngine).getDropSql(dropTableDto.getDatabaseName(), dropTableDto.getTableName(), isForeignTable(dbEngine));
        QueryHistoryTracer.getInstance(dropTableDto.getConnectionUuid(), dropTableDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(dropTableDto.getConnectionUuid(), dropTableDto.getSessionKey())
                .executeStatements(List.of(dropSql));
            return null;
        });
        return DropTableResultDto.fromPrimitives(Primitives.of("dropSql", dropSql));
    }

    /**
     * Solo PostgreSQL tiene tablas foraneas, que piden DROP FOREIGN TABLE: se mira en el catalogo si lo es.
     */
    private boolean isForeignTable(String dbEngine) throws SQLException {
        if (!SqlDialect.PGSQL.equals(dbEngine)) return false;
        Map<String, Object> tablesAndViews = explorerReaderRepositoryFactory
            .getRepository(dropTableDto.getConnectionUuid(), dropTableDto.getSessionKey())
            .getTablesAndViews(dropTableDto.getDatabaseName());
        return tablesAndViews.get(ExplorerKeyEnum.FOREIGN_TABLES) instanceof List<?> foreignTableNames
            && foreignTableNames.contains(dropTableDto.getTableName());
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (dropTableDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (dropTableDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (dropTableDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (dropTableDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
    }
}
