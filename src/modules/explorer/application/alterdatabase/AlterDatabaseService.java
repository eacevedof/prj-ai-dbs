package modules.explorer.application.alterdatabase;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Guarda el "Alter Database" (MySQL/MariaDB): un ALTER DATABASE con lo que cambio (juego de caracteres y cotejamiento,
 * cifrado, solo lectura, comentario). En produccion pide confirmacion (428).
 */
public final class AlterDatabaseService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final DatabaseAlterSqlBuilder databaseAlterSqlBuilder;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private AlterDatabaseDto alterDatabaseDto;
    private DatabaseOptionsEntity original;
    private DatabaseOptionsEntity edited;

    private AlterDatabaseService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.databaseAlterSqlBuilder = DatabaseAlterSqlBuilder.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static AlterDatabaseService getInstance() {
        return new AlterDatabaseService();
    }

    /**
     * @throws ExplorerException
     * @throws SQLException si el servidor rechaza el ALTER: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AlterDatabaseResultDto invoke(AlterDatabaseDto alterDatabaseDto) throws SQLException {
        this.alterDatabaseDto = alterDatabaseDto;
        failIfWrongInput();
        original = DatabaseOptionsEntity.fromPrimitives(alterDatabaseDto.getOriginal());
        edited = DatabaseOptionsEntity.fromPrimitives(alterDatabaseDto.getEdited());
        failIfDatabaseNameMismatch();
        String dbEngine = targetSessionFactory.getDbEngine(alterDatabaseDto.getConnectionUuid());
        if (!SqlDialect.MYSQL.equals(dbEngine)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.ONLY_MYSQL_DATABASE_EDITOR_X, dbEngine));
        }
        List<String> errors = databaseAlterSqlBuilder.getErrors(edited);
        if (!errors.isEmpty()) throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.WRONG_CHARSET_OR_COLLATION_X, String.join(", ", errors)));
        String alterSql = databaseAlterSqlBuilder.getAlterSql(original, edited);
        if (alterSql.isEmpty()) throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.NOTHING_TO_ALTER));
        productionChangeChecker.failIfProductionNotConfirmed(
            alterDatabaseDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(alterDatabaseDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_ALTER_DATABASE_X, original.databaseName()
        );

        QueryHistoryTracer.getInstance(alterDatabaseDto.getConnectionUuid(), original.databaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(alterDatabaseDto.getConnectionUuid(), alterDatabaseDto.getSessionKey())
                .executeStatements(List.of(alterSql));
            return null;
        });
        return AlterDatabaseResultDto.fromPrimitives(Primitives.of("alterSql", alterSql));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (alterDatabaseDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (alterDatabaseDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (alterDatabaseDto.getOriginal().isEmpty() || alterDatabaseDto.getEdited().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "original/edited"));
        }
    }

    /**
     * @throws ExplorerException
     */
    private void failIfDatabaseNameMismatch() {
        if (!original.databaseName().equals(edited.databaseName())) {
            throw ExplorerException.badRequestCustom(__(
                ExplorerMessageEnum.DATABASE_NAME_MISMATCH_X_X, original.databaseName(), edited.databaseName()
            ));
        }
    }
}
