package modules.explorer.application.createdatabase;

import java.sql.SQLException;
import java.util.List;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.entities.DatabaseCreationEntity;
import modules.explorer.domain.services.DatabaseCreateSqlBuilder;
import modules.explorer.domain.services.ProductionChangeChecker;
import modules.explorer.infrastructure.factories.ExplorerWriterRepositoryFactory;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * El "Create Database": CREATE DATABASE (MySQL/MariaDB, SQL Server) o CREATE SCHEMA (PostgreSQL) con las opciones del
 * dialogo. En produccion pide confirmacion (428). Queda en el historial.
 */
public final class CreateDatabaseService {

    private final TargetSessionFactory targetSessionFactory;
    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final ProductionChangeChecker productionChangeChecker;
    private final ExplorerWriterRepositoryFactory explorerWriterRepositoryFactory;
    private CreateDatabaseDto createDatabaseDto;

    private CreateDatabaseService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.productionChangeChecker = ProductionChangeChecker.getInstance();
        this.explorerWriterRepositoryFactory = ExplorerWriterRepositoryFactory.getInstance();
    }

    public static CreateDatabaseService getInstance() {
        return new CreateDatabaseService();
    }

    /**
     * @throws ExplorerException si falta el nombre, una opcion no es valida o el motor no crea BDs
     * @throws SQLException si el servidor rechaza el CREATE: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public CreateDatabaseResultDto invoke(CreateDatabaseDto createDatabaseDto) throws SQLException {
        this.createDatabaseDto = createDatabaseDto;
        failIfWrongInput();
        String dbEngine = targetSessionFactory.getDbEngine(createDatabaseDto.getConnectionUuid());
        DatabaseCreateSqlBuilder databaseCreateSqlBuilder = DatabaseCreateSqlBuilder.getInstance(dbEngine);
        if (!databaseCreateSqlBuilder.isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.CREATE_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        DatabaseCreationEntity databaseCreationEntity = DatabaseCreationEntity.fromPrimitives(Primitives.of(
            "databaseName", createDatabaseDto.getDatabaseName(),
            "characterSet", createDatabaseDto.getCharacterSet(),
            "collation", createDatabaseDto.getCollation(),
            "encryption", createDatabaseDto.getEncryption(),
            "comment", createDatabaseDto.getComment(),
            "owner", createDatabaseDto.getOwner(),
            "isIfNotExists", createDatabaseDto.isIfNotExists()
        ));
        List<String> errors = databaseCreateSqlBuilder.getErrors(databaseCreationEntity);
        if (!errors.isEmpty()) throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.WRONG_DATABASE_OPTIONS_X, String.join(", ", errors)));
        productionChangeChecker.failIfProductionNotConfirmed(
            createDatabaseDto.isConfirmed(), connectionsReaderSqliteRepository.getConnectionByUuid(createDatabaseDto.getConnectionUuid()),
            ExplorerMessageEnum.PRODUCTION_X_CREATE_DATABASE_X, createDatabaseDto.getDatabaseName()
        );

        String createSql = databaseCreateSqlBuilder.getCreateSql(databaseCreationEntity);
        QueryHistoryTracer.getInstance(createDatabaseDto.getConnectionUuid(), createDatabaseDto.getDatabaseName()).getTraced(() -> {
            explorerWriterRepositoryFactory.getRepository(createDatabaseDto.getConnectionUuid(), createDatabaseDto.getSessionKey())
                .executeStatements(List.of(createSql));
            return null;
        });
        return CreateDatabaseResultDto.fromPrimitives(Primitives.of(
            "databaseName", createDatabaseDto.getDatabaseName(),
            "createSql", createSql
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (createDatabaseDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (createDatabaseDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (createDatabaseDto.getDatabaseName().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "databaseName"));
        }
    }
}
