package modules.redis.application.scankeys;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import redis.clients.jedis.exceptions.JedisDataException;
import redis.clients.jedis.exceptions.JedisException;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.redis.domain.enums.RedisConfigEnum;
import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.domain.enums.RedisMessageEnum;
import modules.redis.infrastructure.factories.RedisRepositoryFactory;
import modules.redis.infrastructure.repositories.AbstractKeysReaderRepository;
import modules.redis.domain.exceptions.RedisException;

/**
 * Una pagina de claves (SCAN con patron) para el navegador de Redis. SCAN devuelve pocas claves por vuelta (o ninguna,
 * si el patron filtra mucho): se dan vueltas desde el cursor hasta juntar count claves o acabar, con un tope de
 * vueltas (SCAN_MAX_ROUNDS) para no quedarse leyendo una BD enorme. Hace red: la UI lo llama fuera del hilo de JavaFX.
 */
public final class ScanKeysService {

    private final RedisRepositoryFactory redisRepositoryFactory;

    private ScanKeysDto scanKeysDto;

    private ScanKeysService() {
        this.redisRepositoryFactory = RedisRepositoryFactory.getInstance();
    }

    public static ScanKeysService getInstance() {
        return new ScanKeysService();
    }

    /**
     * @throws RedisException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ScanKeysResultDto invoke(ScanKeysDto scanKeysDto) {
        this.scanKeysDto = scanKeysDto;
        failIfWrongInput();
        try {
            AbstractKeysReaderRepository keysReaderRepository = redisRepositoryFactory.getReaderRepository(
                scanKeysDto.getConnectionUuid(), scanKeysDto.getSessionKey()
            );
            List<Map<String, Object>> keys = new ArrayList<>();
            String cursor = scanKeysDto.getCursor();
            boolean isComplete = false;
            for (int round = 0; round < RedisConfigEnum.SCAN_MAX_ROUNDS && keys.size() < scanKeysDto.getCount(); round++) {
                Map<String, Object> scannedKeys = keysReaderRepository.scanKeys(scanKeysDto.getPattern(), cursor, scanKeysDto.getCount());
                addKeys(keys, scannedKeys.get(RedisKeyEnum.KEYS));
                cursor = getTrimmedString(scannedKeys.get(RedisKeyEnum.NEXT_CURSOR));
                isComplete = RedisConfigEnum.SCAN_FIRST_CURSOR.equals(cursor);
                if (isComplete) break;
            }
            return ScanKeysResultDto.fromPrimitives(Primitives.of(
                RedisKeyEnum.KEYS, keys,
                RedisKeyEnum.NEXT_CURSOR, cursor,
                "isComplete", isComplete
            ));
        }
        // el servidor contesto con un error (WRONGTYPE, sintaxis...): es de la peticion (400), no un servidor caido (503)
        catch (JedisDataException e) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.COULD_NOT_READ_X_X, scanKeysDto.getPattern(), e.getMessage()));
        }
        catch (JedisException e) {
            throw RedisException.serviceUnavailableCustom(__(RedisMessageEnum.COULD_NOT_READ_X_X, scanKeysDto.getPattern(), e.getMessage()));
        }
    }

    @SuppressWarnings("unchecked")
    private void addKeys(List<Map<String, Object>> keys, Object scannedKeys) {
        if (scannedKeys instanceof List<?> list) keys.addAll((List<Map<String, Object>>) list);
    }

    /**
     * @throws RedisException
     */
    private void failIfWrongInput() {
        if (scanKeysDto.getConnectionUuid().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid"));
        }
        if (scanKeysDto.getSessionKey().isEmpty()) {
            throw RedisException.badRequestCustom(__(RedisMessageEnum.FIELD_IS_REQUIRED_X, "sessionKey"));
        }
    }
}
