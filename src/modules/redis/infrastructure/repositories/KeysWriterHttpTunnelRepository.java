package modules.redis.infrastructure.repositories;

import java.nio.charset.StandardCharsets;
import java.util.List;

import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.infrastructure.components.RedisHttpTunnelComponent;

/**
 * Los cambios del navegador de Redis y la consola por el tunel HTTP: lo mismo que KeysWriterRedisRepository, con comandos
 * de redis-cli. El tunel no guarda la sesion: un SELECT n de la consola cambia el &lt;db&gt; que llevan las siguientes
 * peticiones de esta sesion (se comprueba antes con un PING en esa BD).
 */
public final class KeysWriterHttpTunnelRepository extends AbstractKeysWriterRepository {

    private final RedisHttpTunnelComponent redisHttpTunnelComponent;

    private KeysWriterHttpTunnelRepository(RedisHttpTunnelComponent redisHttpTunnelComponent) {
        this.redisHttpTunnelComponent = redisHttpTunnelComponent;
    }

    public static KeysWriterHttpTunnelRepository getInstance(RedisHttpTunnelComponent redisHttpTunnelComponent) {
        return new KeysWriterHttpTunnelRepository(redisHttpTunnelComponent);
    }

    @Override
    public long applyChange(String operation, String key, String field, String value, double score, long ttlSeconds, String newKey, long index) {
        Object reply = switch (operation) {
            case RedisKeyEnum.OP_DELETE -> redisHttpTunnelComponent.getReply("DEL", key);
            case RedisKeyEnum.OP_RENAME -> redisHttpTunnelComponent.getReply("RENAME", key, newKey);
            case RedisKeyEnum.OP_EXPIRE -> redisHttpTunnelComponent.getReply("EXPIRE", key, String.valueOf(ttlSeconds));
            case RedisKeyEnum.OP_PERSIST -> redisHttpTunnelComponent.getReply("PERSIST", key);
            case RedisKeyEnum.OP_STRING_SET -> redisHttpTunnelComponent.getReply("SET", key, value);
            case RedisKeyEnum.OP_HASH_SET -> {
                redisHttpTunnelComponent.getReply("HSET", key, field, value);
                yield 1L;
            }
            case RedisKeyEnum.OP_HASH_DELETE -> redisHttpTunnelComponent.getReply("HDEL", key, field);
            case RedisKeyEnum.OP_LIST_PUSH -> redisHttpTunnelComponent.getReply("RPUSH", key, value);
            case RedisKeyEnum.OP_LIST_SET -> redisHttpTunnelComponent.getReply("LSET", key, String.valueOf(index), value);
            case RedisKeyEnum.OP_LIST_REMOVE -> redisHttpTunnelComponent.getReply("LREM", key, "1", value);
            case RedisKeyEnum.OP_SET_ADD -> redisHttpTunnelComponent.getReply("SADD", key, value);
            case RedisKeyEnum.OP_SET_REMOVE -> redisHttpTunnelComponent.getReply("SREM", key, value);
            case RedisKeyEnum.OP_ZSET_ADD -> {
                redisHttpTunnelComponent.getReply("ZADD", key, redisValueFormatter.getScoreText(score), value);
                yield 1L;
            }
            case RedisKeyEnum.OP_ZSET_REMOVE -> redisHttpTunnelComponent.getReply("ZREM", key, value);
            default -> throw new IllegalArgumentException(operation);
        };
        return redisHttpTunnelComponent.getLong(reply);
    }

    /**
     * SELECT n no va al servidor como tal (no duraria): se prueba la BD con un PING en ella y, si vale, queda como la
     * de la sesion.
     */
    @Override
    public Object executeCommand(List<byte[]> arguments) {
        String commandName = new String(arguments.getFirst(), StandardCharsets.UTF_8);
        if (arguments.size() == 2 && "SELECT".equalsIgnoreCase(commandName)) {
            String databaseIndex = new String(arguments.get(1), StandardCharsets.UTF_8).trim();
            if (databaseIndex.matches("[0-9]+")) {
                String previousDatabase = redisHttpTunnelComponent.getCurrentDatabase();
                redisHttpTunnelComponent.setCurrentDatabase(databaseIndex);
                try {
                    redisHttpTunnelComponent.getReply("PING");
                }
                catch (RuntimeException e) {
                    redisHttpTunnelComponent.setCurrentDatabase(previousDatabase);
                    throw e;
                }
                return "OK".getBytes(StandardCharsets.UTF_8);
            }
        }
        return redisHttpTunnelComponent.getRawReply(arguments);
    }
}
