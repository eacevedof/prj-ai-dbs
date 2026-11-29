package modules.files.infrastructure.factories;

import java.sql.Connection;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.files.infrastructure.repositories.WorkingTablesReaderJdbcRepository;
import modules.files.infrastructure.repositories.WorkingTablesWriterJdbcRepository;

/**
 * El lector y el escritor del SQLite de trabajo de una conexion Ficheros, sobre la sesion de esa clave.
 */
public final class WorkingTablesRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private WorkingTablesRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static WorkingTablesRepositoryFactory getInstance() {
        return new WorkingTablesRepositoryFactory();
    }

    /**
     * El lector.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public WorkingTablesReaderJdbcRepository getReaderRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return WorkingTablesReaderJdbcRepository.getInstance(pdo);
    }

    /**
     * El escritor.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public WorkingTablesWriterJdbcRepository getWriterRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return WorkingTablesWriterJdbcRepository.getInstance(pdo);
    }
}
