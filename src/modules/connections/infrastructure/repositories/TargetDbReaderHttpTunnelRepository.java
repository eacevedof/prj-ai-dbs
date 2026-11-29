package modules.connections.infrastructure.repositories;

import java.sql.SQLException;
import java.util.List;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelCellDecoder;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelClientComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * Feature 13: la BD destino de cualquier motor a traves del tunel HTTP.
 */
public final class TargetDbReaderHttpTunnelRepository extends AbstractTargetDbReaderRepository {

    private final HttpTunnelCellDecoder httpTunnelCellDecoder;

    private TargetDbReaderHttpTunnelRepository() {
        this.httpTunnelCellDecoder = HttpTunnelCellDecoder.getInstance();
    }

    public static TargetDbReaderHttpTunnelRepository getInstance() {
        return new TargetDbReaderHttpTunnelRepository();
    }

    /**
     * Primero el ping del tunel (URL y token) y luego la BD a traves de el.
     */
    @Override
    public String getServerVersion(ConnectionEntity connectionEntity) throws SQLException {
        HttpTunnelClientComponent httpTunnelClientComponent = ConnectionAdapterFactory.getInstance().getHttpTunnelClient(connectionEntity);
        String tunnelVersion = httpTunnelClientComponent.getTunnelVersion();
        String dbEngine = connectionEntity.getDbEngine();
        // la consulta de prueba de cada motor; SQL Server, Redis y MongoDB dan su version en <s_v>
        String probe = switch (dbEngine) {
            case DbEngineEnum.MSSQL -> "SELECT 1";
            case DbEngineEnum.REDIS -> "PING";
            case DbEngineEnum.MONGODB -> "{\"ping\": 1}";
            default -> "SELECT VERSION()";
        };
        String databaseName = DbEngineEnum.MONGODB.equals(dbEngine) ? DbEngineEnum.MONGODB_ADMIN_DATABASE : connectionEntity.getDatabaseName();
        List<HttpTunnelResult> results = httpTunnelClientComponent.execute(probe, databaseName, false);
        if (results.isEmpty()) return __(ConnectionsMessageEnum.HTTP_TUNNEL_X, tunnelVersion);
        HttpTunnelResult firstResult = results.getFirst();
        boolean isVersionInRows = !DbEngineEnum.MSSQL.equals(dbEngine) && !DbEngineEnum.REDIS.equals(dbEngine) && !DbEngineEnum.MONGODB.equals(dbEngine);
        String serverVersion = isVersionInRows
            ? (firstResult.getRows().isEmpty() ? "" : httpTunnelCellDecoder.getText(firstResult.getRows().getFirst().getFirst()))
            : firstResult.getServerVersion();
        return __(ConnectionsMessageEnum.SERVER_X_HTTP_TUNNEL_X, serverVersion, tunnelVersion);
    }
}
