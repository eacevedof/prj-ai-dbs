package modules.explorer.application.renametable;

import java.sql.SQLException;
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
import modules.explorer.domain.services.TableNameValidator;
import modules.explorer.domain.services.TableRenameSqlBuilder;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * F2 sobre una tabla del arbol: la renombra en su BD. El nombre nuevo sigue la regla de TableNameValidator; en SQL
 * Server no puede cambiar de esquema. En una conexion de produccion pide confirmacion (428) antes de tocar nada.
 */
public final class RenameTableService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private RenameTableDto renameTableDto;

    private RenameTableService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static RenameTableService getInstance() {
        return new RenameTableService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si la BD falla (ya existe una tabla con ese nombre...): sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public RenameTableResultDto invoke(RenameTableDto renameTableDto) throws SQLException {
        this.renameTableDto = renameTableDto;
        failIfWrongInput();

        String dbEngine = targetSessionFactory.getDbEngine(renameTableDto.getConnectionUuid());
        TableRenameSqlBuilder tableRenameSqlBuilder = TableRenameSqlBuilder.getInstance(dbEngine);
        String newTableName = getNewTableName(dbEngine, tableRenameSqlBuilder);
        productionChangeChecker.failIfProductionNotConfirmed(
            renameTableDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(renameTableDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_RENAME_X_TO_X, renameTableDto.getTableName(), newTableName
        );

        String renameSql = tableRenameSqlBuilder.getRenameTableSql(renameTableDto.getDatabaseName(), renameTableDto.getTableName(), newTableName);
        QueryHistoryTracer.getInstance(renameTableDto.getConnectionUuid(), renameTableDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(renameTableDto.getConnectionUuid(), renameTableDto.getSessionKey())
                .executeStatements(List.of(renameSql));
            return null;
        });
        return RenameTableResultDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.NEW_TABLE_NAME, newTableName,
            "renameSql", renameSql
        ));
    }

    /**
     * El nombre nuevo tal como saldra en el arbol. En SQL Server se queda en el esquema de la tabla: "pedidos2" de
     * "ventas.pedidos" es "ventas.pedidos2", y escribir otro esquema es un error.
     *
     * @throws ExplorerException
     */
    private String getNewTableName(String dbEngine, TableRenameSqlBuilder tableRenameSqlBuilder) {
        String newTableName = renameTableDto.getNewTableName();
        if (!TableNameValidator.getInstance(dbEngine).isValid(newTableName)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.INVALID_TABLE_NAME_X, newTableName));
        }
        if (!SqlDialect.MSSQL.equals(dbEngine)) return newTableName;

        String tableName = renameTableDto.getTableName();
        String schemaName = tableRenameSqlBuilder.getSchemaPart(tableName);
        if (newTableName.contains(".") && !tableRenameSqlBuilder.getSchemaPart(newTableName).equalsIgnoreCase(schemaName)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.RENAME_SCHEMA_CHANGE_X, newTableName));
        }
        String newObjectName = tableRenameSqlBuilder.getObjectPart(newTableName);
        return tableName.contains(".") ? schemaName + "." + newObjectName : newObjectName;
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (renameTableDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (renameTableDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (renameTableDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (renameTableDto.getTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "tableName"));
        }
        if (renameTableDto.getNewTableName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.NEW_TABLE_NAME));
        }
    }
}
