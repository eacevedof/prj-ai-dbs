package modules.explorer.application.alterdatabase;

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
import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Guarda el "Alter Database" con lo que cambio: en MySQL/MariaDB un ALTER DATABASE (juego de caracteres y cotejamiento,
 * cifrado, solo lectura, comentario); en PostgreSQL el propietario y el comentario del esquema; en SQL Server el
 * cotejamiento y solo lectura. En produccion pide confirmacion (428).
 */
public final class AlterDatabaseService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private AlterDatabaseDto alterDatabaseDto;
    private DatabaseOptionsEntity originalDatabaseOptionsEntity;
    private DatabaseOptionsEntity editedDatabaseOptionsEntity;

    private AlterDatabaseService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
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
        originalDatabaseOptionsEntity = DatabaseOptionsEntity.fromPrimitives(alterDatabaseDto.getOriginal());
        editedDatabaseOptionsEntity = DatabaseOptionsEntity.fromPrimitives(alterDatabaseDto.getEdited());
        failIfDatabaseNameMismatch();
        String dbEngine = targetSessionFactory.getDbEngine(alterDatabaseDto.getConnectionUuid());
        DatabaseAlterSqlBuilder databaseAlterSqlBuilder = DatabaseAlterSqlBuilder.getInstance(dbEngine);
        if (!databaseAlterSqlBuilder.isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.ALTER_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        if (!databaseAlterSqlBuilder.isAlterableDatabase(originalDatabaseOptionsEntity.databaseName())) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.SYSTEM_DATABASE_X_NOT_ALTERABLE, originalDatabaseOptionsEntity.databaseName()));
        }
        List<String> alterStatements = databaseAlterSqlBuilder.getAlterStatements(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
        if (alterStatements.isEmpty()) throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.NOTHING_TO_ALTER));
        productionChangeChecker.failIfProductionNotConfirmed(
            alterDatabaseDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(alterDatabaseDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_ALTER_DATABASE_X, originalDatabaseOptionsEntity.databaseName()
        );

        QueryHistoryTracer.getInstance(alterDatabaseDto.getConnectionUuid(), originalDatabaseOptionsEntity.databaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(alterDatabaseDto.getConnectionUuid(), alterDatabaseDto.getSessionKey())
                .executeStatements(alterStatements);
            return null;
        });
        return AlterDatabaseResultDto.fromPrimitives(Primitives.of(ExplorerKeyEnum.ALTER_SQL, String.join(SqlDialect.STATEMENTS_SEPARATOR, alterStatements)));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (alterDatabaseDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.CONNECTION_UUID));
        }
        if (alterDatabaseDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.SESSION_KEY));
        }
        if (alterDatabaseDto.getOriginal().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.ORIGINAL));
        }
        if (alterDatabaseDto.getEdited().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, ExplorerKeyEnum.EDITED));
        }
    }

    /**
     * @throws ExplorerException
     */
    private void failIfDatabaseNameMismatch() {
        if (!originalDatabaseOptionsEntity.databaseName().equals(editedDatabaseOptionsEntity.databaseName())) {
            throw ExplorerException.badRequestCustom(__(
                ExplorerMessageEnum.DATABASE_NAME_MISMATCH_X_X, originalDatabaseOptionsEntity.databaseName(), editedDatabaseOptionsEntity.databaseName()
            ));
        }
    }
}
