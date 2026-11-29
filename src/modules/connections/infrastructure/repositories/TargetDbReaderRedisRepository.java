package modules.connections.infrastructure.repositories;

import java.sql.SQLException;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.components.RedisClientComponent;
import modules.connections.infrastructure.components.SshTunnelComponent;
import modules.connections.infrastructure.factories.ConnectionAdapterFactory;

/**
 * La BD destino de una conexion Redis por Jedis (directo o por SSH).
 */
public final class TargetDbReaderRedisRepository extends AbstractTargetDbReaderRepository {

    private TargetDbReaderRedisRepository() {
    }

    public static TargetDbReaderRedisRepository getInstance() {
        return new TargetDbReaderRedisRepository();
    }

    /**
     * Abre y cierra un cliente (con su tunel SSH si lo lleva) y lee la version de INFO server. Los errores de Jedis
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
            RedisClientComponent redisClientComponent = RedisClientComponent.getInstance();
            try (Jedis jedis = redisClientComponent.open(
                ConnectionAdapterFactory.getInstance().getRedisTarget(connectionEntity, host, port), redisClientComponent.getTestSocketTimeoutMs()
            )) {
                return redisClientComponent.getServerVersion(jedis);
            }
        }
        catch (JedisException e) {
            throw new SQLException(e.getMessage(), e);
        }
        finally {
            SshTunnelComponent.getInstance().close(openTunnel);
        }
    }
}
