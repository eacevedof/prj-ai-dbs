package modules.explorer.infrastructure.factories;

import java.sql.Connection;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.infrastructure.repositories.TableDefinitionReaderMysqlRepository;

/**
 * El lector de la definicion de una tabla (editor de tablas, MySQL/MariaDB) sobre la sesion de esa clave.
 */
public final class TableDefinitionReaderRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private TableDefinitionReaderRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static TableDefinitionReaderRepositoryFactory getInstance() {
        return new TableDefinitionReaderRepositoryFactory();
    }

    /**
     * MySQL/MariaDB.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public TableDefinitionReaderMysqlRepository getMysqlRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return TableDefinitionReaderMysqlRepository.getInstance(pdo);
    }
}
