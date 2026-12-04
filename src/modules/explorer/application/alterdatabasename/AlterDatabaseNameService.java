package modules.explorer.application.alterdatabasename;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.DatabaseRenameSqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Renombrar BD" del arbol en los motores que lo hacen sin copiar: el esquema en PostgreSQL y la BD en SQL Server
 * (DatabaseRenameSqlBuilder). Nunca una BD de sistema; en una conexion de produccion pide confirmacion (428) antes de
 * tocar nada. Queda en el historial. MySQL/MariaDB van por RenameDatabaseService de dbcopy (volcado y carga).
 */
public final class AlterDatabaseNameService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private AlterDatabaseNameDto alterDatabaseNameDto;

    private AlterDatabaseNameService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static AlterDatabaseNameService getInstance() {
        return new AlterDatabaseNameService();
    }

    /**
     * @throws ExplorerException si falta un campo, el nombre no vale, es una BD de sistema o el motor no renombra
     * @throws SQLException si el servidor rechaza el renombrado: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AlterDatabaseNameResultDto invoke(AlterDatabaseNameDto alterDatabaseNameDto) throws SQLException {
        this.alterDatabaseNameDto = alterDatabaseNameDto;
        failIfWrongInput();
        String dbEngine = targetSessionFactory.getDbEngine(alterDatabaseNameDto.getConnectionUuid());
        DatabaseRenameSqlBuilder databaseRenameSqlBuilder = DatabaseRenameSqlBuilder.getInstance(dbEngine);
        failIfNotRenamable(dbEngine, databaseRenameSqlBuilder);
        productionChangeChecker.failIfProductionNotConfirmed(
            alterDatabaseNameDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(alterDatabaseNameDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_RENAME_X_TO_X, alterDatabaseNameDto.getDatabaseName(), alterDatabaseNameDto.getNewDatabaseName()
        );

        List<String> renameStatements = databaseRenameSqlBuilder.getRenameStatements(
            alterDatabaseNameDto.getDatabaseName(), alterDatabaseNameDto.getNewDatabaseName()
        );
        QueryHistoryTracer.getInstance(alterDatabaseNameDto.getConnectionUuid(), alterDatabaseNameDto.getNewDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(alterDatabaseNameDto.getConnectionUuid(), alterDatabaseNameDto.getSessionKey())
                .executeStatements(renameStatements);
            return null;
        });
        return AlterDatabaseNameResultDto.fromPrimitives(Primitives.of(
            ExplorerKeyEnum.NEW_DATABASE_NAME, alterDatabaseNameDto.getNewDatabaseName(),
            "renameSql", String.join(";\n", renameStatements)
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfNotRenamable(String dbEngine, DatabaseRenameSqlBuilder databaseRenameSqlBuilder) {
        if (!databaseRenameSqlBuilder.isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.RENAME_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        String newDatabaseName = alterDatabaseNameDto.getNewDatabaseName();
        if (!databaseRenameSqlBuilder.isValidName(newDatabaseName)) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.INVALID_DATABASE_NAME_X, newDatabaseName));
        }
        if (SystemDatabaseDetector.getInstance(dbEngine).isSystemDatabase(alterDatabaseNameDto.getDatabaseName())) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.SYSTEM_DATABASE_X_NOT_RENAMABLE, alterDatabaseNameDto.getDatabaseName()));
        }
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (alterDatabaseNameDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (alterDatabaseNameDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (alterDatabaseNameDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
        if (alterDatabaseNameDto.getNewDatabaseName().equals(alterDatabaseNameDto.getDatabaseName())) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.SAME_DATABASE_NAME_X, alterDatabaseNameDto.getNewDatabaseName()));
        }
    }
}
