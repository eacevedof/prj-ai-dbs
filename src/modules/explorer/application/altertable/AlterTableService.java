package modules.explorer.application.altertable;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.entities.TableDefinitionEntity;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.domain.services.TableAlterSqlBuilder;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Guarda el editor de tablas ("Alter Table" de SQLyog, MySQL/MariaDB): valida lo editado, saca las sentencias con
 * TableAlterSqlBuilder (solo lo que cambia) y las ejecuta en orden. En produccion pide confirmacion (428). Un ALTER
 * no va en transaccion en MySQL: si una sentencia falla, las anteriores ya quedaron hechas y el error dice cual fallo.
 */
public final class AlterTableService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final TableAlterSqlBuilder tableAlterSqlBuilder;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private AlterTableDto alterTableDto;
    private TableDefinitionEntity original;
    private TableDefinitionEntity edited;

    private AlterTableService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.tableAlterSqlBuilder = TableAlterSqlBuilder.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static AlterTableService getInstance() {
        return new AlterTableService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si una sentencia falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AlterTableResultDto invoke(AlterTableDto alterTableDto) throws SQLException {
        this.alterTableDto = alterTableDto;
        failIfWrongInput();
        original = TableDefinitionEntity.fromPrimitives(alterTableDto.getOriginal());
        edited = TableDefinitionEntity.fromPrimitives(alterTableDto.getEdited());
        String dbEngine = targetSessionFactory.getDbEngine(alterTableDto.getConnectionUuid());
        if (!SqlDialect.MYSQL.equals(dbEngine)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.ONLY_MYSQL_TABLE_EDITOR_X, dbEngine));
        }
        List<String> errors = tableAlterSqlBuilder.getErrors(edited);
        if (!errors.isEmpty()) throw ExplorerException.badRequestCustom(String.join("\n", errors));
        List<String> statements = tableAlterSqlBuilder.getStatements(alterTableDto.getDatabaseName(), original, edited);
        if (statements.isEmpty()) throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.NOTHING_TO_ALTER));
        productionChangeChecker.failIfProductionNotConfirmed(
            alterTableDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(alterTableDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_ALTER_X, original.tableName()
        );

        QueryHistoryTracer.getInstance(alterTableDto.getConnectionUuid(), alterTableDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(alterTableDto.getConnectionUuid(), alterTableDto.getSessionKey())
                .executeStatements(statements);
            return null;
        });
        return AlterTableResultDto.fromPrimitives(Primitives.of(
            "statements", statements,
            "tableName", edited.tableName()
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (alterTableDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (alterTableDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (alterTableDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (alterTableDto.getOriginal().isEmpty() || alterTableDto.getEdited().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "original/edited"));
        }
    }
}
