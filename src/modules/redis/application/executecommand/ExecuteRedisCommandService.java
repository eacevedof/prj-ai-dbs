package modules.redis.application.executecommand;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

import redis.clients.jedis.exceptions.JedisConnectionException;
import redis.clients.jedis.exceptions.JedisDataException;

import modules.shared.domain.enums.SharedConfigEnum;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.redis.domain.enums.RedisMessageEnum;
import modules.redis.domain.services.RedisCommandLineParser;
import modules.redis.domain.services.RedisDangerousCommandDetector;
import modules.redis.domain.services.RedisReplyFormatter;
import modules.redis.infrastructure.factories.RedisRepositoryFactory;
import modules.redis.infrastructure.repositories.AbstractKeysWriterRepository;
import modules.redis.domain.exceptions.RedisException;

/**
 * Un comando de la consola de Redis, como en redis-cli. Un error de Redis (WRONGTYPE, comando desconocido...) vuelve
 * como resultado, no como excepcion. En una conexion de produccion, los comandos peligrosos (FLUSHDB, DEL, CONFIG
 * SET...) piden confirmacion (428).
 */
public final class ExecuteRedisCommandService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final RedisCommandLineParser redisCommandLineParser;
    private final RedisDangerousCommandDetector redisDangerousCommandDetector;
    private final RedisReplyFormatter redisReplyFormatter;
    private final RedisRepositoryFactory redisRepositoryFactory;
    private ExecuteRedisCommandDto executeRedisCommandDto;

    private ExecuteRedisCommandService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.redisCommandLineParser = RedisCommandLineParser.getInstance();
        this.redisDangerousCommandDetector = RedisDangerousCommandDetector.getInstance();
        this.redisReplyFormatter = RedisReplyFormatter.getInstance();
        this.redisRepositoryFactory = RedisRepositoryFactory.getInstance();
    }

    public static ExecuteRedisCommandService getInstance() {
        return new ExecuteRedisCommandService();
    }

    /**
     * @throws RedisException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ExecuteRedisCommandResultDto invoke(ExecuteRedisCommandDto executeRedisCommandDto) {
        this.executeRedisCommandDto = executeRedisCommandDto;
        failIfWrongInput();
        List<String> arguments;
        List<byte[]> rawArguments;
        try {
            rawArguments = redisCommandLineParser.getRawArguments(executeRedisCommandDto.getCommandLine());
            arguments = rawArguments.stream().map(rawArgument -> new String(rawArgument, StandardCharsets.UTF_8)).toList();
        }
        catch (IllegalArgumentException e) {
            throw RedisException.badRequestCustom(e.getMessage());
        }
        if (arguments.isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.NOTHING_TO_EXECUTE));
        }
        failIfProductionNotConfirmed(arguments);

        AbstractKeysWriterRepository keysWriterRepository = redisRepositoryFactory.getWriterRepository(
            executeRedisCommandDto.getConnectionUuid(), executeRedisCommandDto.getSessionKey()
        );
        long startNanos = System.nanoTime();
        String output;
        boolean isError = false;
        try {
            output = redisReplyFormatter.getText(keysWriterRepository.executeCommand(rawArguments));
        }
        catch (JedisDataException e) {
            output = SharedConfigEnum.CONSOLE_ERROR_PREFIX + e.getMessage();
            isError = true;
        }
        catch (JedisConnectionException e) {
            throw RedisException.serviceUnavailableCustom(e.getMessage());
        }
        return ExecuteRedisCommandResultDto.fromPrimitives(Primitives.of(
            "output", output,
            "isError", isError,
            "elapsedMs", TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos),
            "currentDatabase", redisRepositoryFactory.getReaderRepository(
                executeRedisCommandDto.getConnectionUuid(), executeRedisCommandDto.getSessionKey()
            ).getCurrentDatabase()
        ));
    }

    /**
     * @throws RedisException
     */
    private void failIfProductionNotConfirmed(List<String> arguments) {
        if (executeRedisCommandDto.isConfirmed()) return;
        if (!redisDangerousCommandDetector.isDangerous(arguments)) return;
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(executeRedisCommandDto.getConnectionUuid());
        if (connectionEntity == null || !connectionEntity.isProduction()) return;
        throw RedisException.preconditionRequiredCustom(__(
            RedisMessageEnum.PRODUCTION_X_CONFIRM_X, connectionEntity.getConnectionName(), executeRedisCommandDto.getCommandLine()
        ));
    }

    /**
     * @throws RedisException
     */
    private void failIfWrongInput() {
        if (executeRedisCommandDto.getConnectionUuid().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (executeRedisCommandDto.getSessionKey().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
