package modules.redis.application.createkey;

import redis.clients.jedis.exceptions.JedisException;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.redis.domain.enums.RedisConfigEnum;
import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.domain.enums.RedisMessageEnum;
import modules.redis.infrastructure.factories.RedisRepositoryFactory;
import modules.redis.infrastructure.repositories.AbstractKeysWriterRepository;
import modules.redis.domain.exceptions.RedisException;

/**
 * "Nueva clave" del navegador de Redis: crea una clave de un tipo con su primer elemento y, si se pide, su caducidad.
 * Nunca pisa una clave que ya exista (para cambiarla esta el panel del valor).
 */
public final class CreateKeyService {

    // segundos > 0 que caben en un long (lo que antes se comprobaba con Long.parseLong)
    private static final String TTL_SECONDS_REGEX = "\\+?0*[1-9][0-9]{0,17}";

    private final RedisRepositoryFactory redisRepositoryFactory;
    private CreateKeyDto createKeyDto;

    private CreateKeyService() {
        this.redisRepositoryFactory = RedisRepositoryFactory.getInstance();
    }

    public static CreateKeyService getInstance() {
        return new CreateKeyService();
    }

    /**
     * @throws RedisException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public CreateKeyResultDto invoke(CreateKeyDto createKeyDto) {
        this.createKeyDto = createKeyDto;
        failIfWrongInput();
        double score = getScore();
        long ttlSeconds = getTtlSeconds();

        String key = createKeyDto.getKey();
        try {
            // de una vez (EVAL): mirar si existe y escribir por separado dejaba que otro cliente la creara en medio y se pisaba
            AbstractKeysWriterRepository keysWriterRepository = redisRepositoryFactory.getWriterRepository(
                createKeyDto.getConnectionUuid(), createKeyDto.getSessionKey()
            );
            boolean isKeyCreated = keysWriterRepository.createKeyIfAbsent(
                createKeyDto.getType(), key, createKeyDto.getField(), createKeyDto.getValue(), score, ttlSeconds
            );
            if (!isKeyCreated) throw RedisException.badRequestCustom(__(RedisMessageEnum.KEY_X_ALREADY_EXISTS, key));
        }
        catch (JedisException e) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.COULD_NOT_CHANGE_X_X, key, e.getMessage()));
        }
        return CreateKeyResultDto.fromPrimitives(Primitives.of("key", key));
    }

    /**
     * @throws RedisException
     */
    private void failIfWrongInput() {
        if (createKeyDto.getConnectionUuid().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (createKeyDto.getSessionKey().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
        if (createKeyDto.getKey().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "key"));
        }
        if (!RedisKeyEnum.CREATABLE_TYPES.contains(createKeyDto.getType())) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.TYPE_X_NOT_CREATABLE, createKeyDto.getType()));
        }
        if (RedisKeyEnum.TYPE_HASH.equals(createKeyDto.getType()) && createKeyDto.getField().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "field"));
        }
    }

    /**
     * @throws RedisException
     */
    private double getScore() {
        if (!RedisKeyEnum.TYPE_ZSET.equals(createKeyDto.getType())) return 0;
        if (!createKeyDto.getScore().matches(RedisConfigEnum.SCORE_REGEX)) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.INVALID_SCORE_X, createKeyDto.getScore()));
        }
        return Double.parseDouble(createKeyDto.getScore());
    }

    /**
     * @throws RedisException
     */
    private long getTtlSeconds() {
        if (createKeyDto.getTtlSeconds().isEmpty()) return 0;
        if (!createKeyDto.getTtlSeconds().matches(TTL_SECONDS_REGEX)) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.INVALID_TTL_X, createKeyDto.getTtlSeconds()));
        }
        return Long.parseLong(createKeyDto.getTtlSeconds());
    }
}
