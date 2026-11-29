package modules.query.infrastructure.factories;

import java.sql.Connection;

import modules.shared.domain.services.SqlDialect;

import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.query.infrastructure.repositories.QueryExecutorJdbcRepository;
import modules.query.infrastructure.repositories.TableChangesWriterJdbcRepository;

/**
 * El ejecutor de queries y el escritor de la rejilla, con el dialecto del motor de la conexion, sobre la sesion de esa
 * clave: el servicio no ve la conexion JDBC.
 */
public final class QueryRepositoryFactory {

    private final TargetSessionFactory targetSessionFactory;

    private QueryRepositoryFactory() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static QueryRepositoryFactory getInstance() {
        return new QueryRepositoryFactory();
    }

    /**
     * El ejecutor del editor y de los ficheros .sql.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public QueryExecutorJdbcRepository getQueryExecutorRepository(String connectionUuid, String sessionKey) {
        String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return QueryExecutorJdbcRepository.getInstance(pdo, SqlDialect.getInstance(dbEngine));
    }

    /**
     * El escritor de los cambios de la rejilla de Datos.
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public TableChangesWriterJdbcRepository getTableChangesWriterRepository(String connectionUuid, String sessionKey) {
        String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
        Connection pdo = targetSessionFactory.getSession(connectionUuid, sessionKey);
        return TableChangesWriterJdbcRepository.getInstance(pdo, SqlDialect.getInstance(dbEngine));
    }
}
