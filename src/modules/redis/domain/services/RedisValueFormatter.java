package modules.redis.domain.services;

import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import modules.redis.domain.enums.RedisKeyEnum;

/**
 * El valor de una clave como lo ensena el navegador: los Reader dan los datos tal cual (bytes, el score como numero o
 * como el texto del tunel, los campos de un stream como pares) y aqui se pasan a texto. Un binario (no UTF-8) sale
 * como 0x en hexadecimal: leido como String, Jedis lo decodificaria con caracteres de reemplazo y se veria, y se
 * reescribiria, cambiado.
 */
public final class RedisValueFormatter {

    private static final String HEX_PREFIX = "0x";
    private static final String SCORE_PATTERN = "-?\\d+(\\.\\d+)?([eE][-+]?\\d+)?";

    private final RedisReplyFormatter redisReplyFormatter;

    private RedisValueFormatter() {
        this.redisReplyFormatter = RedisReplyFormatter.getInstance();
    }

    public static RedisValueFormatter getInstance() {
        return new RedisValueFormatter();
    }

    /**
     * El valor que da el Reader (STRING_BYTES y filas con celdas en crudo) con stringValue, isBinary y las filas en
     * texto; las de un set, ordenadas.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> getDisplayKeyValue(Map<String, Object> keyValue) {
        Map<String, Object> displayKeyValue = new LinkedHashMap<>(keyValue);
        String type = String.valueOf(keyValue.get(RedisKeyEnum.TYPE));
        displayKeyValue.remove(RedisKeyEnum.STRING_BYTES);
        if (RedisKeyEnum.TYPE_STRING.equals(type)) {
            byte[] bytes = keyValue.get(RedisKeyEnum.STRING_BYTES) instanceof byte[] raw ? raw : new byte[0];
            String text = redisReplyFormatter.getUtf8OrNull(bytes);
            displayKeyValue.put(RedisKeyEnum.IS_BINARY, text == null);
            displayKeyValue.put(RedisKeyEnum.STRING_VALUE, text == null ? getHexText(bytes) : text);
        }
        List<List<String>> rows = new ArrayList<>();
        for (List<Object> row : (List<List<Object>>) keyValue.getOrDefault(RedisKeyEnum.ROWS, List.of())) {
            List<String> displayRow = new ArrayList<>(row.size());
            for (int i = 0; i < row.size(); i++) {
                boolean isScore = RedisKeyEnum.TYPE_ZSET.equals(type) && i == 1;
                displayRow.add(isScore ? getScoreText(row.get(i)) : getDisplayText(row.get(i)));
            }
            rows.add(List.copyOf(displayRow));
        }
        if (RedisKeyEnum.TYPE_SET.equals(type)) rows.sort((left, right) -> left.getFirst().compareTo(right.getFirst()));
        displayKeyValue.put(RedisKeyEnum.ROWS, rows);
        displayKeyValue.putIfAbsent(RedisKeyEnum.IS_BINARY, false);
        displayKeyValue.putIfAbsent(RedisKeyEnum.STRING_VALUE, "");
        return displayKeyValue;
    }

    /**
     * 1.0 → "1", 2.5 → "2.5": como los ensena redis-cli (y como se escribe en ZADD: Redis lo acepta igual).
     */
    public String getScoreText(double score) {
        return score == Math.rint(score) && !Double.isInfinite(score) ? String.valueOf((long) score) : String.valueOf(score);
    }

    /**
     * Un score de Jedis (numero) o del tunel (texto); un texto que no es un numero (inf) sale tal cual.
     */
    private String getScoreText(Object score) {
        if (score instanceof Number number) return getScoreText(number.doubleValue());
        String text = score == null ? null : String.valueOf(score);
        if (text == null || !text.matches(SCORE_PATTERN)) return text;
        return getScoreText(Double.parseDouble(text));
    }

    /**
     * Una celda: bytes como el string (texto si es UTF-8, si no 0x en hexadecimal), los campos de un stream como el
     * toString de un Map ({campo=valor, ...}) y el resto como texto.
     */
    private String getDisplayText(Object cell) {
        if (cell instanceof byte[] bytes) {
            String text = redisReplyFormatter.getUtf8OrNull(bytes);
            return text == null ? getHexText(bytes) : text;
        }
        if (cell instanceof List<?> pairs) return getFieldsText(pairs);
        return String.valueOf(cell);
    }

    private String getFieldsText(List<?> pairs) {
        List<String> fields = new ArrayList<>();
        for (Object pair : pairs) {
            if (pair instanceof List<?> fieldAndValue && fieldAndValue.size() == 2) fields.add(fieldAndValue.getFirst() + "=" + fieldAndValue.get(1));
        }
        return "{" + String.join(", ", fields) + "}";
    }

    private String getHexText(byte[] bytes) {
        return HEX_PREFIX + HexFormat.of().formatHex(bytes);
    }
}
