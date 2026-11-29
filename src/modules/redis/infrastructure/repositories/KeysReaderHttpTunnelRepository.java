package modules.redis.infrastructure.repositories;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import modules.redis.domain.enums.RedisConfigEnum;
import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.infrastructure.components.RedisHttpTunnelComponent;

/**
 * El navegador de Redis por el tunel HTTP: lo mismo que KeysReaderRedisRepository, con comandos de redis-cli. Lo que Jedis
 * hace con un pipeline (TYPE y PTTL de cada clave) va en un lote: una peticion.
 */
public final class KeysReaderHttpTunnelRepository extends AbstractKeysReaderRepository {

    private final RedisHttpTunnelComponent redisHttpTunnelComponent;

    private KeysReaderHttpTunnelRepository(RedisHttpTunnelComponent redisHttpTunnelComponent) {
        this.redisHttpTunnelComponent = redisHttpTunnelComponent;
    }

    public static KeysReaderHttpTunnelRepository getInstance(RedisHttpTunnelComponent redisHttpTunnelComponent) {
        return new KeysReaderHttpTunnelRepository(redisHttpTunnelComponent);
    }

    /**
     * SCAN da dos filas: el cursor y el array de claves en JSON.
     */
    @Override
    public Map<String, Object> scanKeys(String pattern, String cursor, int count) {
        List<String> scanRows = redisHttpTunnelComponent.getTexts(
            redisHttpTunnelComponent.getReply("SCAN", cursor, "MATCH", pattern, "COUNT", String.valueOf(count))
        );
        String nextCursor = scanRows.isEmpty() ? "0" : scanRows.getFirst();
        List<String> keyNames = scanRows.size() < 2 ? List.of() : redisHttpTunnelComponent.getJsonTexts(scanRows.get(1));
        List<List<String>> commands = new ArrayList<>();
        for (String keyName : keyNames) {
            commands.add(List.of("TYPE", keyName));
            commands.add(List.of("PTTL", keyName));
        }
        List<Object> replies = commands.isEmpty() ? List.of() : redisHttpTunnelComponent.getReplies(commands);
        List<Map<String, Object>> keys = new ArrayList<>();
        for (int i = 0; i < keyNames.size(); i++) {
            keys.add(Primitives.of(
                RedisKeyEnum.KEY, keyNames.get(i),
                RedisKeyEnum.TYPE, redisHttpTunnelComponent.getText(replies.get(i * 2)),
                RedisKeyEnum.TTL_MS, redisHttpTunnelComponent.getLong(replies.get(i * 2 + 1))
            ));
        }
        return Primitives.of(RedisKeyEnum.KEYS, keys, RedisKeyEnum.NEXT_CURSOR, nextCursor);
    }

    @Override
    public boolean hasKey(String key) {
        return redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("EXISTS", key)) > 0;
    }

    @Override
    public Map<String, Object> getKeyValue(String key, int limit) {
        List<Object> typeAndTtl = redisHttpTunnelComponent.getReplies(List.of(List.of("TYPE", key), List.of("PTTL", key)));
        String type = redisHttpTunnelComponent.getText(typeAndTtl.getFirst());
        Map<String, Object> keyValue = new LinkedHashMap<>();
        keyValue.put(RedisKeyEnum.KEY, key);
        keyValue.put(RedisKeyEnum.TYPE, type);
        keyValue.put(RedisKeyEnum.TTL_MS, redisHttpTunnelComponent.getLong(typeAndTtl.get(1)));
        List<String> columns = List.of();
        List<List<Object>> rows = new ArrayList<>();
        long size = 0;
        switch (type == null ? "" : type) {
            case RedisKeyEnum.TYPE_STRING -> {
                Object reply = redisHttpTunnelComponent.getReply("GET", key);
                byte[] bytes = reply instanceof byte[] raw ? raw : new byte[0];
                keyValue.put(RedisKeyEnum.STRING_BYTES, bytes);
                size = bytes.length;
            }
            case RedisKeyEnum.TYPE_HASH -> {
                columns = List.of("field", "value");
                size = redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("HLEN", key));
                for (List<String> pair : getPairs(scanCollection("HSCAN", key, limit * 2))) {
                    if (rows.size() >= limit) break;
                    rows.add(List.copyOf(pair));
                }
            }
            case RedisKeyEnum.TYPE_LIST -> {
                columns = List.of("index", "value");
                size = redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("LLEN", key));
                List<String> items = redisHttpTunnelComponent.getTexts(redisHttpTunnelComponent.getReply("LRANGE", key, "0", String.valueOf(limit - 1)));
                for (int i = 0; i < items.size(); i++) rows.add(List.of(i, items.get(i)));
            }
            case RedisKeyEnum.TYPE_SET -> {
                columns = List.of("member");
                size = redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("SCARD", key));
                for (String member : scanCollection("SSCAN", key, limit)) {
                    if (rows.size() >= limit) break;
                    rows.add(List.of(member));
                }
            }
            case RedisKeyEnum.TYPE_ZSET -> {
                columns = List.of("member", "score");
                size = redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("ZCARD", key));
                List<String> flat = redisHttpTunnelComponent.getTexts(redisHttpTunnelComponent.getReply("ZRANGE", key, "0", String.valueOf(limit - 1), "WITHSCORES"));
                for (List<String> pair : getPairs(flat)) rows.add(List.copyOf(pair));
            }
            case RedisKeyEnum.TYPE_STREAM -> {
                columns = List.of("id", "fields");
                size = redisHttpTunnelComponent.getLong(redisHttpTunnelComponent.getReply("XLEN", key));
                for (String entryJson : redisHttpTunnelComponent.getTexts(redisHttpTunnelComponent.getReply("XRANGE", key, "-", "+", "COUNT", String.valueOf(limit)))) {
                    List<String> entry = redisHttpTunnelComponent.getJsonTexts(entryJson);
                    if (entry.size() < 2) continue;
                    rows.add(List.of(entry.getFirst(), getPairs(redisHttpTunnelComponent.getJsonTexts(entry.get(1)))));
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
     * HSCAN/SSCAN hasta tener maxItems elementos o acabar: cada vuelta da el cursor y el array (en JSON).
     */
    private List<String> scanCollection(String command, String key, int maxItems) {
        List<String> items = new ArrayList<>();
        String cursor = "0";
        do {
            List<String> page = redisHttpTunnelComponent.getTexts(
                redisHttpTunnelComponent.getReply(command, key, cursor, "COUNT", String.valueOf(Math.min(maxItems, RedisConfigEnum.ITEMS_SCAN_COUNT)))
            );
            if (page.isEmpty()) break;
            cursor = page.getFirst();
            if (page.size() > 1) items.addAll(redisHttpTunnelComponent.getJsonTexts(page.get(1)));
        } while (!"0".equals(cursor) && items.size() < maxItems);
        return items;
    }

    private List<List<String>> getPairs(List<String> flat) {
        List<List<String>> pairs = new ArrayList<>();
        for (int i = 0; i + 1 < flat.size(); i += 2) pairs.add(List.of(flat.get(i), flat.get(i + 1)));
        return pairs;
    }

    @Override
    public long getCurrentDatabase() {
        String currentDatabase = redisHttpTunnelComponent.getCurrentDatabase();
        return currentDatabase.matches("[0-9]+") ? Long.parseLong(currentDatabase) : 0;
    }
}
