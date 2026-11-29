package modules.explorer.infrastructure.factories;

import java.sql.Connection;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.infrastructure.repositories.ExplorerWriterJdbcRepository;

/**
 * El escritor del arbol (DDL de BD y tablas) sobre la sesion de esa clave: el servicio no ve la conexion JDBC.
 */
public final class ExplorerWriterRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private ExplorerWriterRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static ExplorerWriterRepositoryFactory getInstance() {
        return new ExplorerWriterRepositoryFactory();
    }

    /**
     * El de la sesion de esa clave.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ExplorerWriterJdbcRepository getRepository(String connectionUuid, String sessionKey) {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return ExplorerWriterJdbcRepository.getInstance(pdo);
    }
}
