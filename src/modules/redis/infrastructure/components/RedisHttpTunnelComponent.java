package modules.redis.infrastructure.components;

import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLTimeoutException;
import java.util.ArrayList;
import java.util.List;

import org.bson.BsonArray;
import org.bson.BsonValue;

import redis.clients.jedis.exceptions.JedisConnectionException;
import redis.clients.jedis.exceptions.JedisDataException;
import redis.clients.jedis.exceptions.JedisException;

/**
 * Lo comun a los repositorios de Redis por el tunel HTTP: mandar comandos y leer el bloque (columna "value" y el tipo
 * de respuesta en &lt;t&gt;: string, integer, nil, array; contrato sqlyog-tunnel-aidbs §4). No conoce la sesion del
 * tunel: recibe el canal (TunnelChannel) que manda los comandos y recuerda la BD activa.
 * <p>
 * EXCEPCION DOCUMENTADA a «los repositorios no capturan» (DDD 18): el SQLException del tunel se traduce aqui a la
 * familia de Jedis, para que los servicios de Redis traten igual las dos vias sin cambiar (un error de Redis o del
 * comando = JedisDataException; red, HTTP, tiempo o destino no permitido = JedisConnectionException).
 */
public final class RedisHttpTunnelComponent {

    private static final String TYPE_INTEGER = "integer";
    private static final String TYPE_NIL = "nil";
    private static final String TYPE_ARRAY = "array";
    // los fallos del propio tunel (red, HTTP, respuesta rota) empiezan asi; un error de Redis no
    private static final String TUNNEL_ERROR_PREFIX = "tunnel:";
    private static final String UNEXPECTED_INTEGER_REPLY = TUNNEL_ERROR_PREFIX + " unexpected integer reply: ";
    // 2003: destino fuera de YOG_ALLOWED_HOSTS o sin conexion con Redis
    private static final int CONNECTION_ERROR_CODE = 2003;

    private final TunnelChannel tunnelChannel;

    private RedisHttpTunnelComponent(TunnelChannel tunnelChannel) {
        this.tunnelChannel = tunnelChannel;
    }

    public static RedisHttpTunnelComponent getInstance(TunnelChannel tunnelChannel) {
        return new RedisHttpTunnelComponent(tunnelChannel);
    }

    /**
     * El indice de BD de la sesion (el tunel no guarda sesion: viaja en cada peticion).
     */
    public String getCurrentDatabase() {
        return tunnelChannel.getCurrentDatabase();
    }

    /**
     * SELECT n de la consola: solo cambia el &lt;db&gt; de las siguientes peticiones.
     */
    public void setCurrentDatabase(String databaseIndex) {
        tunnelChannel.setCurrentDatabase(databaseIndex);
    }

    /**
     * Un comando: su respuesta como la da Jedis (byte[], Long, List de byte[] o null).
     */
    public Object getReply(String... arguments) {
        return getReply(getResult(getArguments(arguments)));
    }

    public Object getRawReply(List<byte[]> arguments) {
        return getReply(getResult(arguments));
    }

    /**
     * Varios comandos en una peticion: una respuesta por comando, en orden.
     */
    public List<Object> getReplies(List<List<String>> commands) {
        List<List<byte[]>> rawCommands = new ArrayList<>();
        for (List<String> command : commands) rawCommands.add(getArguments(command.toArray(String[]::new)));
        List<TunnelReply> results;
        try {
            results = tunnelChannel.executeBatch(rawCommands);
        }
        catch (SQLException e) {
            throw getJedisException(e);
        }
        List<Object> replies = new ArrayList<>();
        for (TunnelReply result : results) replies.add(getReply(result));
        return replies;
    }

    public String getText(Object reply) {
        if (reply == null) return null;
        if (reply instanceof byte[] bytes) return new String(bytes, StandardCharsets.UTF_8);
        return String.valueOf(reply);
    }

    public long getLong(Object reply) {
        if (reply instanceof Long number) return number;
        String text = getText(reply);
        if ("OK".equals(text)) return 1;
        return text != null && text.matches("-?\\d+") ? Long.parseLong(text) : 0;
    }

    /**
     * Los elementos de una respuesta array como texto (un elemento anidado llega como JSON).
     */
    public List<String> getTexts(Object reply) {
        List<String> texts = new ArrayList<>();
        if (reply instanceof List<?> items) {
            for (Object item : items) texts.add(getText(item));
        }
        return texts;
    }

    /**
     * Un elemento anidado (el array de claves de SCAN, una entrada de XRANGE): JSON a lista; lo anidado dentro, como
     * su JSON.
     */
    public List<String> getJsonTexts(String json) {
        List<String> texts = new ArrayList<>();
        if (json == null || json.isBlank()) return texts;
        for (BsonValue value : BsonArray.parse(json)) {
            texts.add(value.isString() ? value.asString().getValue() : value.isArray() ? getJson(value.asArray()) : value.toString());
        }
        return texts;
    }

    private String getJson(BsonArray bsonArray) {
        List<String> items = new ArrayList<>();
        for (BsonValue value : bsonArray) items.add(value.isString() ? "\"" + value.asString().getValue().replace("\\", "\\\\").replace("\"", "\\\"") + "\"" : value.isArray() ? getJson(value.asArray()) : value.toString());
        return "[" + String.join(",", items) + "]";
    }

    private TunnelReply getResult(List<byte[]> arguments) {
        try {
            return tunnelChannel.execute(arguments);
        }
        catch (SQLException e) {
            throw getJedisException(e);
        }
    }

    private Object getReply(TunnelReply result) {
        String replyType = result.replyType();
        List<List<byte[]>> rows = result.rows();
        return switch (replyType) {
            case TYPE_NIL -> null;
            case TYPE_INTEGER -> rows.isEmpty() || rows.getFirst().isEmpty() ? 0L : getInteger(rows.getFirst().getFirst());
            case TYPE_ARRAY -> {
                List<Object> items = new ArrayList<>();
                for (List<byte[]> row : rows) items.add(row.isEmpty() ? null : row.getFirst());
                yield items;
            }
            default -> rows.isEmpty() || rows.getFirst().isEmpty() ? null : rows.getFirst().getFirst();
        };
    }

    /**
     * Un integer que no es un numero es una respuesta rota del tunel: como un fallo de protocolo de Jedis
     * (JedisConnectionException), no un NumberFormatException que se salte el mapeo de errores de los servicios.
     */
    private long getInteger(byte[] value) {
        String text = value == null ? "" : new String(value, StandardCharsets.UTF_8).trim();
        try {
            return Long.parseLong(text);
        }
        catch (NumberFormatException e) {
            throw new JedisConnectionException(UNEXPECTED_INTEGER_REPLY + text, e);
        }
    }

    private List<byte[]> getArguments(String... arguments) {
        List<byte[]> rawArguments = new ArrayList<>();
        for (String argument : arguments) rawArguments.add(argument.getBytes(StandardCharsets.UTF_8));
        return rawArguments;
    }

    private JedisException getJedisException(SQLException e) {
        if (e instanceof SQLTimeoutException || e.getErrorCode() == CONNECTION_ERROR_CODE || e.getMessage() == null || e.getMessage().startsWith(TUNNEL_ERROR_PREFIX)) {
            return new JedisConnectionException(e.getMessage(), e);
        }
        return new JedisDataException(e.getMessage());
    }

    /**
     * La sesion del tunel: manda uno o varios comandos (sus argumentos, el primero es el nombre) con la BD activa, que
     * recuerda aqui porque el tunel no guarda sesion.
     */
    public interface TunnelChannel {

        /**
         * @throws SQLException con el texto de Redis (codigo 0), 1064 si el tunel no entiende la linea o 2003 si el
         *                      destino no esta permitido
         */
        TunnelReply execute(List<byte[]> arguments) throws SQLException;

        /**
         * Una respuesta por comando, en orden.
         * @throws SQLException si alguno falla (el tunel para ahi)
         */
        List<TunnelReply> executeBatch(List<List<byte[]>> commands) throws SQLException;

        String getCurrentDatabase();

        void setCurrentDatabase(String databaseIndex);
    }

    /**
     * Un &lt;result&gt; del tunel: el tipo de respuesta (string, integer, nil, array; vacio si no lo dice) y sus filas.
     */
    public record TunnelReply(String replyType, List<List<byte[]>> rows) {
    }
}
