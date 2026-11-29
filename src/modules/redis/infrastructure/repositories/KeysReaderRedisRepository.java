package modules.redis.infrastructure.repositories;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import redis.clients.jedis.Jedis;
import redis.clients.jedis.Pipeline;
import redis.clients.jedis.Response;
import redis.clients.jedis.params.ScanParams;
import redis.clients.jedis.resps.ScanResult;
import redis.clients.jedis.resps.StreamEntry;
import redis.clients.jedis.resps.Tuple;

import modules.shared.domain.Primitives;

import modules.redis.domain.enums.RedisConfigEnum;
import modules.redis.domain.enums.RedisKeyEnum;

/**
 * Lo que lee el navegador de Redis: claves por SCAN (nunca KEYS, que bloquea el servidor) con su tipo y TTL, y el valor
 * de una clave segun su tipo, con un tope de elementos.
 */
public final class KeysReaderRedisRepository extends AbstractKeysReaderRepository {

    private final Jedis jedis;

    private KeysReaderRedisRepository(Jedis jedis) {
        this.jedis = jedis;
    }

    public static KeysReaderRedisRepository getInstance(Jedis jedis) {
        return new KeysReaderRedisRepository(jedis);
    }

    /**
     * Una vuelta de SCAN: las claves que encajan con el patron (el servidor mira unas "count" por vuelta, puede
     * devolver menos o ninguna) y su tipo y TTL en un pipeline. next_cursor "0" = no hay mas.
     */
    @Override
    public Map<String, Object> scanKeys(String pattern, String cursor, int count) {
        ScanResult<String> scanResult = jedis.scan(cursor, new ScanParams().match(pattern).count(count));
        List<String> keyNames = scanResult.getResult();
        List<Response<String>> types = new ArrayList<>();
        List<Response<Long>> ttls = new ArrayList<>();
        // Jedis 5 sigue "en pipeline" tras sync() hasta que se cierra: sin el close, el siguiente uso de esta
        // conexion falla con "Cannot use Jedis when in Pipeline"
        try (Pipeline pipeline = jedis.pipelined()) {
            for (String keyName : keyNames) {
                types.add(pipeline.type(keyName));
                ttls.add(pipeline.pttl(keyName));
            }
            pipeline.sync();
        }
        List<Map<String, Object>> keys = new ArrayList<>();
        for (int i = 0; i < keyNames.size(); i++) {
            keys.add(Primitives.of(
                RedisKeyEnum.KEY, keyNames.get(i),
                RedisKeyEnum.TYPE, types.get(i).get(),
                RedisKeyEnum.TTL_MS, ttls.get(i).get()
            ));
        }
        return Primitives.of(RedisKeyEnum.KEYS, keys, RedisKeyEnum.NEXT_CURSOR, scanResult.getCursor());
    }

    @Override
    public boolean hasKey(String key) {
        return jedis.exists(key);
    }

    /**
     * Tipo, TTL (-1 sin caducidad), tamaño y valor en crudo: los bytes del string o, en las colecciones, sus primeros
     * "limit" elementos como filas (bytes, el score como numero, los campos de un stream como pares). El texto lo pone
     * RedisValueFormatter. Tipo "none" si la clave no existe.
     */
    @Override
    public Map<String, Object> getKeyValue(String key, int limit) {
        String type = jedis.type(key);
        Map<String, Object> keyValue = new LinkedHashMap<>();
        keyValue.put(RedisKeyEnum.KEY, key);
        keyValue.put(RedisKeyEnum.TYPE, type);
        keyValue.put(RedisKeyEnum.TTL_MS, jedis.pttl(key));
        byte[] keyBytes = key.getBytes(StandardCharsets.UTF_8);
        List<String> columns = List.of();
        List<List<Object>> rows = new ArrayList<>();
        long size = 0;
        switch (type) {
            case RedisKeyEnum.TYPE_STRING -> {
                byte[] bytes = jedis.get(keyBytes);
                keyValue.put(RedisKeyEnum.STRING_BYTES, bytes);
                size = bytes == null ? 0 : bytes.length;
            }
            case RedisKeyEnum.TYPE_HASH -> {
                columns = List.of("field", "value");
                size = jedis.hlen(keyBytes);
                String cursor = ScanParams.SCAN_POINTER_START;
                do {
                    ScanResult<Map.Entry<byte[], byte[]>> page = jedis.hscan(keyBytes, cursor.getBytes(StandardCharsets.UTF_8), new ScanParams().count(Math.min(limit, RedisConfigEnum.ITEMS_SCAN_COUNT)));
                    for (Map.Entry<byte[], byte[]> entry : page.getResult()) {
                        if (rows.size() >= limit) break;
                        rows.add(List.of(entry.getKey(), entry.getValue()));
                    }
                    cursor = page.getCursor();
                } while (!ScanParams.SCAN_POINTER_START.equals(cursor) && rows.size() < limit);
            }
            case RedisKeyEnum.TYPE_LIST -> {
                columns = List.of("index", "value");
                size = jedis.llen(keyBytes);
                List<byte[]> items = jedis.lrange(keyBytes, 0, limit - 1);
                for (int i = 0; i < items.size(); i++) rows.add(List.of(i, items.get(i)));
            }
            case RedisKeyEnum.TYPE_SET -> {
                columns = List.of("member");
                size = jedis.scard(keyBytes);
                String cursor = ScanParams.SCAN_POINTER_START;
                do {
                    ScanResult<byte[]> page = jedis.sscan(keyBytes, cursor.getBytes(StandardCharsets.UTF_8), new ScanParams().count(Math.min(limit, RedisConfigEnum.ITEMS_SCAN_COUNT)));
                    for (byte[] member : page.getResult()) {
                        if (rows.size() >= limit) break;
                        rows.add(List.of(member));
                    }
                    cursor = page.getCursor();
                } while (!ScanParams.SCAN_POINTER_START.equals(cursor) && rows.size() < limit);
            }
            case RedisKeyEnum.TYPE_ZSET -> {
                columns = List.of("member", "score");
                size = jedis.zcard(keyBytes);
                for (Tuple tuple : jedis.zrangeWithScores(keyBytes, 0, limit - 1)) {
                    rows.add(List.of(tuple.getBinaryElement(), tuple.getScore()));
                }
            }
            case RedisKeyEnum.TYPE_STREAM -> {
                columns = List.of("id", "fields");
                size = jedis.xlen(key);
                for (StreamEntry streamEntry : jedis.xrange(key, "-", "+", limit)) {
                    rows.add(List.of(streamEntry.getID().toString(), getFieldPairs(streamEntry.getFields())));
                }
            }
            default -> {
            }
        }
        keyValue.put(RedisKeyEnum.SIZE, size);
        keyValue.put(RedisKeyEnum.COLUMNS, columns);
        keyValue.put(RedisKeyEnum.ROWS, rows);
        return keyValue;
    }

    /**
     * Los campos de una entrada de stream como pares [campo, valor], en el orden del Map de Jedis.
     */
    private List<List<String>> getFieldPairs(Map<String, String> fields) {
        List<List<String>> pairs = new ArrayList<>();
        for (Map.Entry<String, String> field : fields.entrySet()) pairs.add(List.of(field.getKey(), field.getValue()));
        return pairs;
    }

    /**
     * La BD de la sesion, sin ir al servidor: SELECT n en la consola va por jedis.select() (Writer.executeCommand) y la
     * BD con la que se abrio la conexion tambien (RedisClientComponent.open), asi que Jedis la sabe.
     */
    @Override
    public long getCurrentDatabase() {
        return jedis.getDB();
    }
}
