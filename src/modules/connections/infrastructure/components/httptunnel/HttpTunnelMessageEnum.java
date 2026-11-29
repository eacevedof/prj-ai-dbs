package modules.connections.infrastructure.components.httptunnel;

/**
 * Los mensajes de error del tunel HTTP (cliente y sesion JDBC), en ingles: es un adaptador de protocolo y sus errores
 * no son del dominio de connections. Los que empiezan por {@link #PREFIX} no llevan traduccion en los .po:
 * RedisHttpTunnelComponent y MongoHttpTunnelComponent (con su propia constante) distinguen por ese prefijo un fallo
 * del tunel de un error del comando.
 */
public final class HttpTunnelMessageEnum {

    public static final String PREFIX = "tunnel:";
    public static final String PHP_EXTENSION_MISSING = "tunnel: a PHP extension is missing (pdo, dom or pdo_mysql)";
    public static final String HTTP_404 = "tunnel: HTTP 404, check the URL and its access token";
    public static final String HTTP_STATUS_X = "tunnel: HTTP {0}";
    public static final String REQUEST_CANCELLED = "tunnel: request cancelled";
    public static final String REQUEST_INTERRUPTED = "tunnel: request interrupted";
    public static final String NO_ANSWER_IN_X_S = "tunnel: no answer in {0} s";
    public static final String ERROR_X = "tunnel: {0}";
    public static final String TUNNEL_ERROR = "tunnel error";
    public static final String UNEXPECTED_ANSWER_X = "tunnel: unexpected answer, is it the SQLyog tunnel? {0}";
    public static final String EMPTY = "(empty)";
    public static final String EMPTY_ANSWER = "tunnel: empty answer";
    public static final String SESSION_CLOSED = "tunnel session is closed";
    public static final String NOT_SUPPORTED_X = "not supported over the HTTP tunnel: {0}";
    public static final String TRANSACTIONS_SPAN_ONE_REQUEST = "transactions span one request over the HTTP tunnel";
    public static final String NOT_A_WRAPPER_FOR_X = "not a wrapper for {0}";
    public static final String NO_RESULT_SET = "the statement returned no result set";
    public static final String NOT_A_PREPARED_STATEMENT = "not a prepared statement";
    public static final String NOT_A_NUMBER_X = "not a number: {0}";
    public static final String COLUMN_X_NOT_FOUND = "column not found: {0}";
    public static final String NO_CURRENT_ROW = "no current row";
    public static final String COLUMN_INDEX_X_OUT_OF_RANGE = "column index out of range: {0}";

    private HttpTunnelMessageEnum() {
    }
}
