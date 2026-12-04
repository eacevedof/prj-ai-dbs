package modules.explorer.infrastructure.factories;

import java.sql.Connection;

import modules.shared.domain.services.SqlDialect;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMssqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMysqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderPgsqlRepository;
import modules.explorer.infrastructure.repositories.InterfaceDatabaseOptionsReaderRepository;

/**
 * Los lectores de opciones de BD (crear y alterar) de cada motor, sobre la sesion de esa clave.
 */
public final class DatabaseOptionsReaderRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private DatabaseOptionsReaderRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static DatabaseOptionsReaderRepositoryFactory getInstance() {
        return new DatabaseOptionsReaderRepositoryFactory();
    }

    /**
     * El lector del motor: PostgreSQL y SQL Server tienen el suyo y el resto (MySQL/MariaDB) el de MySQL.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public InterfaceDatabaseOptionsReaderRepository getRepository(String dbEngine, String connectionUuid, String sessionKey) {
        return switch (dbEngine) {
            case SqlDialect.PGSQL -> getPgsqlRepository(connectionUuid, sessionKey);
            case SqlDialect.MSSQL -> getMssqlRepository(connectionUuid, sessionKey);
            default -> getMysqlRepository(connectionUuid, sessionKey);
        };
    }

    /**
     * MySQL/MariaDB.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DatabaseOptionsReaderMysqlRepository getMysqlRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DatabaseOptionsReaderMysqlRepository.getInstance(pdo);
    }

    /**
     * PostgreSQL.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DatabaseOptionsReaderPgsqlRepository getPgsqlRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DatabaseOptionsReaderPgsqlRepository.getInstance(pdo);
    }

    /**
     * SQL Server.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DatabaseOptionsReaderMssqlRepository getMssqlRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DatabaseOptionsReaderMssqlRepository.getInstance(pdo);
    }
}
