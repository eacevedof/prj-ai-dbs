package modules.connections.infrastructure.repositories;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import modules.shared.domain.services.SqlDialect;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * La BD destino de un motor SQL por JDBC (directo o por SSH).
 */
public final class TargetDbReaderJdbcRepository extends AbstractTargetDbReaderRepository {

    private static final int TEST_SOCKET_TIMEOUT_MS = 8000;

    private TargetDbReaderJdbcRepository() {
    }

    public static TargetDbReaderJdbcRepository getInstance() {
        return new TargetDbReaderJdbcRepository();
    }

    /**
     * Abre y cierra una conexion (y su tunel SSH si lo lleva) y devuelve la version que da la consulta de su dialecto
     * (SELECT VERSION() en MySQL).
     */
    @Override
    public String getServerVersion(ConnectionEntity connectionEntity) throws SQLException {
        SshTunnelComponent sshTunnelComponent = SshTunnelComponent.getInstance();
        SshTunnelComponent.OpenTunnel openTunnel = null;
        try {
            String host = connectionEntity.getHost();
            int port = connectionEntity.getPort();
            if (connectionEntity.isSshEnabled()) {
                openTunnel = openTunnel(connectionEntity);
                host = SshTunnelComponent.LOCAL_HOST;
                port = openTunnel.localPort();
            }
            String versionSql = SqlDialect.getInstance(connectionEntity.getDbEngine()).getServerVersionSql();
            try (Connection connection = ConnectionAdapterFactory.getInstance().getJdbcConnection(connectionEntity, host, port, TEST_SOCKET_TIMEOUT_MS);
                 Statement statement = connection.createStatement();
                 ResultSet resultSet = statement.executeQuery(versionSql)) {
                return resultSet.next() ? resultSet.getString(1) : "";
            }
        }
        finally {
            sshTunnelComponent.close(openTunnel);
        }
    }
}
