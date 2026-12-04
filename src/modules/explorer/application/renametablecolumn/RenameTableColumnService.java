package modules.explorer.application.renametablecolumn;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.domain.services.TableNameValidator;
import modules.explorer.domain.services.TableRenameSqlBuilder;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * F2 sobre una columna del arbol: la renombra sin tocar su tipo (RENAME COLUMN; sp_rename en SQL Server). En una
 * conexion de produccion pide confirmacion (428) antes de tocar nada.
 */
public final class RenameTableColumnService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private RenameTableColumnDto renameTableColumnDto;

    private RenameTableColumnService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static RenameTableColumnService getInstance() {
        return new RenameTableColumnService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla (la columna ya existe, MySQL anterior a 8...): sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public RenameTableColumnResultDto invoke(RenameTableColumnDto renameTableColumnDto) throws SQLException {
        this.renameTableColumnDto = renameTableColumnDto;
        failIfWrongInput();

        String dbEngine = targetSessionFactory.getDbEngine(renameTableColumnDto.getConnectionUuid());
        failIfWrongColumnName(dbEngine, renameTableColumnDto.getNewColumnName());
        productionChangeChecker.failIfProductionNotConfirmed(
            renameTableColumnDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(renameTableColumnDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_RENAME_X_TO_X,
            renameTableColumnDto.getTableName() + "." + renameTableColumnDto.getColumnName(), renameTableColumnDto.getNewColumnName()
        );

        String renameSql = TableRenameSqlBuilder.getInstance(dbEngine).getRenameColumnSql(
            renameTableColumnDto.getDatabaseName(), renameTableColumnDto.getTableName(),
            renameTableColumnDto.getColumnName(), renameTableColumnDto.getNewColumnName()
        );
        QueryHistoryTracer.getInstance(renameTableColumnDto.getConnectionUuid(), renameTableColumnDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(renameTableColumnDto.getConnectionUuid(), renameTableColumnDto.getSessionKey())
                .executeStatements(List.of(renameSql));
            return null;
        });
        return RenameTableColumnResultDto.fromPrimitives(Primitives.of("renameSql", renameSql));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongColumnName(String dbEngine, String newColumnName) {
        if (TableNameValidator.getInstance(dbEngine).isValidColumn(newColumnName)) return;
        throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.INVALID_COLUMN_NAME_X, newColumnName));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (renameTableColumnDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (renameTableColumnDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (renameTableColumnDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (renameTableColumnDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
        if (renameTableColumnDto.getColumnName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.OLD_COLUMN_NAME));
        }
    }
}
