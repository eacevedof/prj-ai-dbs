package modules.dbcopy.infrastructure.factories;

import java.sql.Connection;
import java.sql.SQLException;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.dbcopy.infrastructure.repositories.DbCopyReaderMysqlRepository;
import modules.dbcopy.infrastructure.repositories.DbCopyRowsReaderJdbcRepository;
import modules.dbcopy.infrastructure.repositories.DbCopyWriterJdbcRepository;
import modules.dbcopy.infrastructure.repositories.DbCopyWriterMysqlRepository;

/**
 * Los repositorios de la copia, el volcado y el renombrado de BD sobre la sesion de esa clave: el servicio no ve la
 * conexion JDBC. Dos llamadas con la misma clave van sobre la misma sesion.
 */
public final class DbCopyRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private DbCopyRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static DbCopyRepositoryFactory getInstance() {
        return new DbCopyRepositoryFactory();
    }

    /**
     * El lector MySQL/MariaDB (objetos, CREATE, identidad del servidor).
     * @throws SQLException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DbCopyReaderMysqlRepository getReaderMysqlRepository(String connectionUuid, String sessionKey) throws SQLException {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DbCopyReaderMysqlRepository.getInstance(pdo);
    }

    /**
     * El escritor MySQL/MariaDB.
     * @throws SQLException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DbCopyWriterMysqlRepository getWriterMysqlRepository(String connectionUuid, String sessionKey) throws SQLException {
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DbCopyWriterMysqlRepository.getInstance(pdo);
    }

    /**
     * El lector de filas de cualquier motor SQL (copia entre motores), con el motor de la conexion.
     * @throws SQLException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DbCopyRowsReaderJdbcRepository getRowsReaderRepository(String connectionUuid, String sessionKey) throws SQLException {
        String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DbCopyRowsReaderJdbcRepository.getInstance(pdo, dbEngine);
    }

    /**
     * El escritor de cualquier motor SQL (copia entre motores): el destino es el motor de la conexion; sourceEngine,
     * el del origen (traduce los tipos).
     * @throws SQLException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public DbCopyWriterJdbcRepository getWriterJdbcRepository(String connectionUuid, String sessionKey, String sourceEngine) throws SQLException {
        String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return DbCopyWriterJdbcRepository.getInstance(pdo, sourceEngine, dbEngine);
    }
}
