package modules.explorer.infrastructure.factories;

import java.sql.Connection;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMssqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderMysqlRepository;
import modules.explorer.infrastructure.repositories.DatabaseOptionsReaderPgsqlRepository;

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
