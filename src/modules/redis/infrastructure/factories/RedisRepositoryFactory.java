package modules.redis.infrastructure.factories;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;
import modules.connections.infrastructure.components.httptunnel.RedisHttpTunnelSessionComponent;
import modules.connections.infrastructure.factories.RedisSessionFactory;

import modules.redis.infrastructure.components.RedisHttpTunnelComponent;
import modules.redis.infrastructure.repositories.AbstractKeysReaderRepository;
import modules.redis.infrastructure.repositories.AbstractKeysWriterRepository;
import modules.redis.infrastructure.repositories.KeysReaderHttpTunnelRepository;
import modules.redis.infrastructure.repositories.KeysReaderRedisRepository;
import modules.redis.infrastructure.repositories.KeysWriterHttpTunnelRepository;
import modules.redis.infrastructure.repositories.KeysWriterRedisRepository;

/**
 * Los repositorios de Redis de una conexion, sobre la sesion de esa clave: por Jedis (directo o SSH) o, si la conexion
 * va por el tunel HTTP, por el tunel. Los servicios piden aqui y no saben por donde va.
 */
public final class RedisRepositoryFactory {

    private RedisRepositoryFactory() {
    }

    public static RedisRepositoryFactory getInstance() {
        return new RedisRepositoryFactory();
    }

    /**
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AbstractKeysReaderRepository getReaderRepository(String connectionUuid, String sessionKey) {
        RedisSessionFactory redisSessionFactory = RedisSessionFactory.getInstance();
        if (redisSessionFactory.isHttpTunnel(connectionUuid)) {
            return KeysReaderHttpTunnelRepository.getInstance(getTunnelComponent(redisSessionFactory.getTunnelSession(connectionUuid, sessionKey)));
        }
        return KeysReaderRedisRepository.getInstance(redisSessionFactory.getSession(connectionUuid, sessionKey));
    }

    /**
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public AbstractKeysWriterRepository getWriterRepository(String connectionUuid, String sessionKey) {
        RedisSessionFactory redisSessionFactory = RedisSessionFactory.getInstance();
        if (redisSessionFactory.isHttpTunnel(connectionUuid)) {
            return KeysWriterHttpTunnelRepository.getInstance(getTunnelComponent(redisSessionFactory.getTunnelSession(connectionUuid, sessionKey)));
        }
        return KeysWriterRedisRepository.getInstance(redisSessionFactory.getSession(connectionUuid, sessionKey));
    }

    /**
     * El canal del tunel HTTP para RedisHttpTunnelComponent, que no conoce la sesion: cada resultado con su tipo de
     * respuesta (&lt;t&gt;, la primera "tabla" de columna) y sus filas.
     */
    private RedisHttpTunnelComponent getTunnelComponent(RedisHttpTunnelSessionComponent redisHttpTunnelSessionComponent) {
        return RedisHttpTunnelComponent.getInstance(new RedisHttpTunnelComponent.TunnelChannel() {
            @Override
            public RedisHttpTunnelComponent.TunnelReply execute(List<byte[]> arguments) throws SQLException {
                return getReply(redisHttpTunnelSessionComponent.execute(arguments));
            }

            @Override
            public List<RedisHttpTunnelComponent.TunnelReply> executeBatch(List<List<byte[]>> commands) throws SQLException {
                List<RedisHttpTunnelComponent.TunnelReply> replies = new ArrayList<>();
                for (HttpTunnelResult result : redisHttpTunnelSessionComponent.executeBatch(commands)) replies.add(getReply(result));
                return replies;
            }

            @Override
            public String getCurrentDatabase() {
                return redisHttpTunnelSessionComponent.getCurrentDatabase();
            }

            @Override
            public void setCurrentDatabase(String databaseIndex) {
                redisHttpTunnelSessionComponent.setCurrentDatabase(databaseIndex);
            }

            private RedisHttpTunnelComponent.TunnelReply getReply(HttpTunnelResult result) {
                String replyType = result.getColumnTables().isEmpty() ? "" : result.getColumnTables().getFirst();
                return new RedisHttpTunnelComponent.TunnelReply(replyType, result.getRows());
            }
        });
    }
}
