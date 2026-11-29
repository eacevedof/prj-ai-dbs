package modules.connections.infrastructure.repositories;

import java.sql.SQLException;

import com.mongodb.MongoException;
import com.mongodb.client.MongoClient;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.MongoClientComponent;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * La BD destino de una conexion MongoDB por el driver (directo o por SSH).
 */
public final class TargetDbReaderMongoRepository extends AbstractTargetDbReaderRepository {

    private TargetDbReaderMongoRepository() {
    }

    public static TargetDbReaderMongoRepository getInstance() {
        return new TargetDbReaderMongoRepository();
    }

    /**
     * Abre y cierra un cliente (con su tunel SSH si lo lleva) y lee la version de buildInfo. Los errores del driver
     * suben como SQLException para que el servicio los trate igual que los de JDBC.
     */
    @Override
    public String getServerVersion(ConnectionEntity connectionEntity) throws SQLException {
        SshTunnelComponent.OpenTunnel openTunnel = null;
        try {
            String host = connectionEntity.getHost();
            int port = connectionEntity.getPort();
            if (connectionEntity.isSshEnabled()) {
                openTunnel = openTunnel(connectionEntity);
                host = SshTunnelComponent.LOCAL_HOST;
                port = openTunnel.localPort();
            }
            MongoClientComponent mongoClientComponent = MongoClientComponent.getInstance();
            try (MongoClient mongoClient = mongoClientComponent.open(
                ConnectionAdapterFactory.getInstance().getMongoTarget(connectionEntity, host, port), mongoClientComponent.getTestSocketTimeoutMs()
            )) {
                return mongoClientComponent.getServerVersion(mongoClient);
            }
        }
        catch (MongoException e) {
            throw new SQLException(e.getMessage(), e);
        }
        finally {
            SshTunnelComponent.getInstance().close(openTunnel);
        }
    }
}
