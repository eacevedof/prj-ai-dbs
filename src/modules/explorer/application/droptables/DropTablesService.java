package modules.explorer.application.droptables;

import java.sql.SQLException;
import java.util.ArrayList;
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
 * "Eliminar N tablas seleccionadas" del arbol: DROP TABLE de varias tablas de una BD a la vez, con sus datos. En una
 * conexion de produccion pide confirmacion (428) antes de tocar nada. Queda en el historial.
 */
public final class DropTablesService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private DropTablesDto dropTablesDto;

    private DropTablesService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static DropTablesService getInstance() {
        return new DropTablesService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla (una tabla no existe, una FK de fuera la referencia...): sube tal cual hasta
     *                      el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DropTablesResultDto invoke(DropTablesDto dropTablesDto) throws SQLException {
        this.dropTablesDto = dropTablesDto;
        List<String> tableNames = getUniqueTableNames();
        failIfWrongInput(tableNames);
        productionChangeChecker.failIfProductionNotConfirmed(
            dropTablesDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(dropTablesDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_DROP_X_TABLES_OF_X, tableNames.size(), dropTablesDto.getDatabaseName()
        );

        String dbEngine = targetSessionFactory.getDbEngine(dropTablesDto.getConnectionUuid());
        List<String> dropStatements = TableDropSqlBuilder.getInstance(dbEngine).getDropStatements(
            dropTablesDto.getDatabaseName(), tableNames, getForeignTableNames(dbEngine)
        );
        QueryHistoryTracer.getInstance(dropTablesDto.getConnectionUuid(), dropTablesDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(dropTablesDto.getConnectionUuid(), dropTablesDto.getSessionKey())
                .executeStatements(dropStatements);
            return null;
        });
        return DropTablesResultDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.DROPPED_TABLES, tableNames.size(),
            ExplorerKeyEnum.DROP_SQL, String.join(SqlDialect.STATEMENTS_SEPARATOR, dropStatements)
        ));
    }

    /**
     * Sin vacios ni repetidos, en el orden recibido.
     */
    private List<String> getUniqueTableNames() {
        List<String> uniqueTableNames = new ArrayList<>();
        for (String tableName : dropTablesDto.getTableNames()) {
            if (!tableName.isEmpty() && !uniqueTableNames.contains(tableName)) {
                uniqueTableNames.add(tableName);
            }
        }
        return uniqueTableNames;
    }

    /**
     * Solo PostgreSQL tiene tablas foraneas, que piden DROP FOREIGN TABLE: se miran en el catalogo.
     */
    private List<String> getForeignTableNames(String dbEngine) throws SQLException {
        if (!SqlDialect.PGSQL.equals(dbEngine)) return List.of();
        Map<String, Object> tablesAndViews = explorerReaderRepositoryFactory
            .getRepository(dropTablesDto.getConnectionUuid(), dropTablesDto.getSessionKey())
            .getTablesAndViews(dropTablesDto.getDatabaseName());
        return tablesAndViews.get(ExplorerKeyEnum.FOREIGN_TABLES) instanceof List<?> foreignTableNames
            ? foreignTableNames.stream().map(String::valueOf).toList()
            : List.of();
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput(List<String> tableNames) {
        if (dropTablesDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.CONNECTION_UUID));
        }
        if (dropTablesDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.SESSION_KEY));
        }
        if (dropTablesDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.DB_NAME));
        }
        if (tableNames.isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.TABLE_NAMES));
        }
    }
}
