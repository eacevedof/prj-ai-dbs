package modules.explorer.application.truncatetable;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.domain.services.TableTruncateSqlBuilder;
import modules.explorer.infrastructure.factories.ExplorerReaderRepositoryFactory;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Vaciar tabla" del arbol: TRUNCATE de la tabla (se borran todas sus filas, la tabla se queda). En una conexion de
 * produccion pide confirmacion (428) antes de tocar nada.
 */
public final class TruncateTableService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerReaderRepositoryFactory explorerReaderRepositoryFactory;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private TruncateTableDto truncateTableDto;

    private TruncateTableService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerReaderRepositoryFactory = ExplorerReaderRepositoryFactory.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static TruncateTableService getInstance() {
        return new TruncateTableService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla (la tabla no existe, una FK la referencia...): sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public TruncateTableResultDto invoke(TruncateTableDto truncateTableDto) throws SQLException {
        this.truncateTableDto = truncateTableDto;
        failIfWrongInput();
        productionChangeChecker.failIfProductionNotConfirmed(
            truncateTableDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(truncateTableDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_TRUNCATE_X, truncateTableDto.getTableName()
        );

        String dbEngine = targetSessionFactory.getDbEngine(truncateTableDto.getConnectionUuid());
        TableTruncateSqlBuilder tableTruncateSqlBuilder = TableTruncateSqlBuilder.getInstance(dbEngine);
        String truncateSql = tableTruncateSqlBuilder.getTruncateSql(truncateTableDto.getDatabaseName(), truncateTableDto.getTableName());
        List<String> statements = new ArrayList<>(List.of(truncateSql));
        if (dbEngine.equals(SqlDialect.SQLITE) && tableTruncateSqlBuilder.isAutoincrementTable(
            explorerReaderRepositoryFactory.getRepository(truncateTableDto.getConnectionUuid(), truncateTableDto.getSessionKey())
                .getTableCreateStatement(truncateTableDto.getDatabaseName(), truncateTableDto.getTableName())
        )) {
            statements.add(tableTruncateSqlBuilder.getResetAutoincrementSql(truncateTableDto.getDatabaseName(), truncateTableDto.getTableName()));
        }
        QueryHistoryTracer.getInstance(truncateTableDto.getConnectionUuid(), truncateTableDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(truncateTableDto.getConnectionUuid(), truncateTableDto.getSessionKey())
                .executeStatements(statements);
            return null;
        });
        return TruncateTableResultDto.fromPrimitives(Primitives.of(ExplorerKeyEnum.TRUNCATE_SQL, truncateSql));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (truncateTableDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.CONNECTION_UUID));
        }
        if (truncateTableDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.SESSION_KEY));
        }
        if (truncateTableDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.DB_NAME));
        }
        if (truncateTableDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.TABLE_NAME));
        }
    }
}
