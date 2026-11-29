package modules.explorer.application.getcreatedatabaseoptions;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.history.application.recordqueryhistory.QueryHistoryTracer;

import modules.explorer.domain.enums.ExplorerKeyEnum;
import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.services.DatabaseCreateSqlBuilder;
import modules.explorer.infrastructure.factories.DatabaseOptionsReaderRepositoryFactory;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMssqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMysqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderPgsqlRepository;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * Lo que abre el "Crear BD": las opciones que acepta el CREATE del motor de la conexion (MySQL/MariaDB, PostgreSQL o
 * SQL Server).
 */
public final class GetCreateDatabaseOptionsService {

    private static final String COLUMN_DEFAULT_ENCRYPTION = "DEFAULT_ENCRYPTION";
    private static final String COLUMN_SCHEMA_COMMENT = "SCHEMA_COMMENT";

    private final TargetSessionFactory targetSessionFactory;
    private final DatabaseOptionsReaderRepositoryFactory databaseOptionsReaderRepositoryFactory;
    private GetCreateDatabaseOptionsDto getCreateDatabaseOptionsDto;

    private GetCreateDatabaseOptionsService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.databaseOptionsReaderRepositoryFactory = DatabaseOptionsReaderRepositoryFactory.getInstance();
    }

    public static GetCreateDatabaseOptionsService getInstance() {
        return new GetCreateDatabaseOptionsService();
    }

    /**
     * @throws ExplorerException si falta un campo o el motor no crea BDs
     * @throws SQLException si la BD falla: sube tal cual hasta el controller
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public GetCreateDatabaseOptionsResultDto invoke(GetCreateDatabaseOptionsDto getCreateDatabaseOptionsDto) throws SQLException {
        this.getCreateDatabaseOptionsDto = getCreateDatabaseOptionsDto;
        return QueryHistoryTracer.getInstance(getCreateDatabaseOptionsDto.getConnectionUuid(), "").getTraced(this::getResult);
    }

    private GetCreateDatabaseOptionsResultDto getResult() throws SQLException {
        failIfWrongInput();
        String dbEngine = targetSessionFactory.getDbEngine(getCreateDatabaseOptionsDto.getConnectionUuid());
        if (!DatabaseCreateSqlBuilder.getInstance(dbEngine).isSupported()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.CREATE_DATABASE_NOT_SUPPORTED_X, dbEngine));
        }
        return switch (dbEngine) {
            case SqlDialect.MYSQL -> getMysqlResult();
            case SqlDialect.PGSQL -> getPgsqlResult();
            default -> getMssqlResult();
        };
    }

    private GetCreateDatabaseOptionsResultDto getMysqlResult() throws SQLException {
        DatabaseOptionsReaderMysqlRepository databaseOptionsReaderMysqlRepository = databaseOptionsReaderRepositoryFactory.getMysqlRepository(
            getCreateDatabaseOptionsDto.getConnectionUuid(), getCreateDatabaseOptionsDto.getSessionKey()
        );
        Map<String, Object> serverDefaults = databaseOptionsReaderMysqlRepository.getServerDefaults();
        List<String> schemataColumnNames = databaseOptionsReaderMysqlRepository.getSchemataColumnNames();
        return GetCreateDatabaseOptionsResultDto.fromPrimitives(Primitives.of(
            "dbEngine", SqlDialect.MYSQL,
            "defaultCharacterSet", serverDefaults.get(ExplorerKeyEnum.CHARACTER_SET),
            "defaultCollation", serverDefaults.get(ExplorerKeyEnum.COLLATION),
            "collationsByCharacterSet", databaseOptionsReaderMysqlRepository.getCollationsByCharacterSet(),
            "isEncryptionSupported", schemataColumnNames.contains(COLUMN_DEFAULT_ENCRYPTION),
            "isCommentSupported", schemataColumnNames.contains(COLUMN_SCHEMA_COMMENT)
        ));
    }

    private GetCreateDatabaseOptionsResultDto getPgsqlResult() throws SQLException {
        DatabaseOptionsReaderPgsqlRepository databaseOptionsReaderPgsqlRepository = databaseOptionsReaderRepositoryFactory.getPgsqlRepository(
            getCreateDatabaseOptionsDto.getConnectionUuid(), getCreateDatabaseOptionsDto.getSessionKey()
        );
        return GetCreateDatabaseOptionsResultDto.fromPrimitives(Primitives.of(
            "dbEngine", SqlDialect.PGSQL,
            "owners", databaseOptionsReaderPgsqlRepository.getRoleNames(),
            "defaultOwner", databaseOptionsReaderPgsqlRepository.getCurrentRole()
        ));
    }

    private GetCreateDatabaseOptionsResultDto getMssqlResult() throws SQLException {
        DatabaseOptionsReaderMssqlRepository databaseOptionsReaderMssqlRepository = databaseOptionsReaderRepositoryFactory.getMssqlRepository(
            getCreateDatabaseOptionsDto.getConnectionUuid(), getCreateDatabaseOptionsDto.getSessionKey()
        );
        return GetCreateDatabaseOptionsResultDto.fromPrimitives(Primitives.of(
            "dbEngine", SqlDialect.MSSQL,
            "defaultCollation", databaseOptionsReaderMssqlRepository.getServerCollation(),
            "collations", databaseOptionsReaderMssqlRepository.getCollationNames()
        ));
    }

    /**
     * @throws ExplorerException
     */
    private void failIfWrongInput() {
        if (getCreateDatabaseOptionsDto.getConnectionUuid().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (getCreateDatabaseOptionsDto.getSessionKey().isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
