package modules.connections.infrastructure.components.httptunnel;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLFeatureNotSupportedException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Una sesion contra el MySQL a traves del tunel HTTP, presentada como java.sql.Connection: asi el arbol, el editor,
 * la pestaña Datos y el autocompletado funcionan sin saber que no hay JDBC detras. Solo se implementa lo que usa
 * aidbs; el resto lanza SQLFeatureNotSupportedException.
 * <p>
 * El tunel no guarda estado entre peticiones: la BD activa (MySQL y SQL Server) la recuerda esta sesion (USE y setCatalog) y va en cada
 * una. Sin transacciones entre peticiones: lo que necesita atomicidad va en un solo lote ({@link #executeBatch}).
 * Los ? de las sentencias preparadas se sustituyen por literales con el ParameterInliner que se le da (el del motor:
 * SqlLiteralQuoter). No conoce motores ni conexiones guardadas: lo monta ConnectionAdapterFactory.
 */
public final class HttpTunnelSessionComponent {

    private static final Pattern USE_PATTERN = Pattern.compile("^\\s*USE\\s+(`(?:[^`]|``)+`|\\[(?:[^\\]]|\\]\\])+\\]|[^\\s;`\\[]+)\\s*;?\\s*$", Pattern.CASE_INSENSITIVE);

    private final HttpTunnelClientComponent httpTunnelClientComponent;
    private final boolean isDatabaseRemembered;
    private final ParameterInliner parameterInliner;
    private final HttpTunnelMessageFormatter httpTunnelMessageFormatter;
    private final HttpTunnelProxyComponent httpTunnelProxyComponent;
    private volatile String currentDatabase;
    private volatile boolean isClosed;

    /**
     * Cambia los ? de una sentencia preparada por los literales de sus parametros, con las comillas del motor.
     */
    @FunctionalInterface
    public interface ParameterInliner {
        /**
         * @throws IllegalArgumentException si no coinciden el numero de ? y el de parametros
         */
        String getInlined(String sql, List<Object> params);
    }

    private HttpTunnelSessionComponent(
        HttpTunnelClientComponent httpTunnelClientComponent,
        boolean isDatabaseRemembered,
        String initialDatabase,
        ParameterInliner parameterInliner
    ) {
        this.httpTunnelClientComponent = httpTunnelClientComponent;
        this.isDatabaseRemembered = isDatabaseRemembered;
        this.parameterInliner = parameterInliner;
        this.httpTunnelMessageFormatter = HttpTunnelMessageFormatter.getInstance();
        this.httpTunnelProxyComponent = HttpTunnelProxyComponent.getInstance();
        this.currentDatabase = initialDatabase == null ? "" : initialDatabase;
    }

    /**
     * isDatabaseRemembered: MySQL y SQL Server (la BD activa de USE y setCatalog viaja en cada peticion); en PostgreSQL
     * y SQLite la BD es siempre la de la conexion. initialDatabase: la BD de la conexion (en PostgreSQL, sin ella,
     * "postgres", como por JDBC).
     */
    public static HttpTunnelSessionComponent getInstance(
        HttpTunnelClientComponent httpTunnelClientComponent,
        boolean isDatabaseRemembered,
        String initialDatabase,
        ParameterInliner parameterInliner
    ) {
        return new HttpTunnelSessionComponent(httpTunnelClientComponent, isDatabaseRemembered, initialDatabase, parameterInliner);
    }

    /**
     * La sesion como java.sql.Connection. unwrap(HttpTunnelSessionComponent.class) devuelve esta sesion. En PostgreSQL y SQLite
     * la BD que viaja en cada peticion es siempre la de la conexion: alli USE y el cambio de esquema no se recuerdan
     * (el tunel no guarda search_path entre peticiones), y el esquema activo es el de por defecto (public).
     */
    public Connection getConnection() {
        return httpTunnelProxyComponent.getProxy(Connection.class, new ConnectionHandler());
    }

    public String getCurrentDatabase() {
        return currentDatabase;
    }

    /**
     * Varias sentencias en una sola peticion y en una sola conexion del tunel, en orden; si una falla, el tunel para
     * ahi y la conexion se cierra (un START TRANSACTION sin COMMIT se deshace solo). Devuelve el resultado de la ultima.
     */
    public HttpTunnelResult executeBatch(List<String> statements) throws SQLException {
        throwIfClosed();
        List<HttpTunnelResult> results = httpTunnelClientComponent.execute(String.join(";\n", statements), currentDatabase, true);
        if (results.isEmpty()) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.EMPTY_ANSWER));
        return results.getLast();
    }

    private List<HttpTunnelResult> execute(String sql) throws SQLException {
        throwIfClosed();
        List<HttpTunnelResult> results = httpTunnelClientComponent.execute(sql, currentDatabase, false);
        Matcher useMatcher = USE_PATTERN.matcher(sql);
        if (isDatabaseRemembered && useMatcher.matches()) currentDatabase = getUnquoted(useMatcher.group(1));
        return results;
    }

    private void throwIfClosed() throws SQLException {
        if (isClosed) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.SESSION_CLOSED));
    }

    private String getUnquoted(String identifier) {
        if (identifier.length() >= 2 && identifier.startsWith("`") && identifier.endsWith("`")) {
            return identifier.substring(1, identifier.length() - 1).replace("``", "`");
        }
        if (identifier.length() >= 2 && identifier.startsWith("[") && identifier.endsWith("]")) {
            return identifier.substring(1, identifier.length() - 1).replace("]]", "]");
        }
        return identifier;
    }

    public final class ConnectionHandler {

        public Statement createStatement() {
            return httpTunnelProxyComponent.getProxy(Statement.class, new StatementHandler(null));
        }

        public PreparedStatement prepareStatement(String sql) {
            return httpTunnelProxyComponent.getProxy(PreparedStatement.class, new StatementHandler(sql));
        }

        public void setCatalog(String databaseName) {
            if (!isDatabaseRemembered) return;
            currentDatabase = databaseName == null ? "" : databaseName;
        }

        public String getCatalog() {
            return currentDatabase;
        }

        /**
         * PostgreSQL por el tunel: cada peticion es una sesion nueva, asi que el search_path no se puede fijar.
         */
        public void setSchema(String schemaName) {
        }

        public String getSchema() {
            return isDatabaseRemembered ? currentDatabase : "public";
        }

        public boolean getAutoCommit() {
            return true;
        }

        /**
         * Sin transacciones entre peticiones: lo atomico va por executeBatch.
         */
        public void setAutoCommit(boolean isAutoCommit) throws SQLException {
            if (!isAutoCommit) throw new SQLFeatureNotSupportedException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.TRANSACTIONS_SPAN_ONE_REQUEST));
        }

        public void commit() {
        }

        public void rollback() {
        }

        public boolean isClosed() {
            return isClosed;
        }

        public boolean isValid(int timeoutSeconds) {
            return !isClosed;
        }

        public void close() {
            isClosed = true;
            httpTunnelClientComponent.cancel();
        }

        public java.sql.SQLWarning getWarnings() {
            return null;
        }

        public void clearWarnings() {
        }

        public boolean isWrapperFor(Class<?> type) {
            return type == HttpTunnelSessionComponent.class;
        }

        public <T> T unwrap(Class<T> type) throws SQLException {
            if (type == HttpTunnelSessionComponent.class) return type.cast(HttpTunnelSessionComponent.this);
            throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NOT_A_WRAPPER_FOR_X, type.getName()));
        }
    }

    public final class StatementHandler {

        private final String preparedSql;
        private final Map<Integer, Object> params = new TreeMap<>();
        private List<HttpTunnelResult> results = List.of();
        private int resultIndex;
        private int maxRows;
        private boolean isStatementClosed;

        StatementHandler(String preparedSql) {
            this.preparedSql = preparedSql;
        }

        public boolean execute(String sql) throws SQLException {
            run(sql);
            return hasCurrentResultSet();
        }

        public boolean execute() throws SQLException {
            return execute(getPreparedSqlWithParams());
        }

        public ResultSet executeQuery(String sql) throws SQLException {
            run(sql);
            ResultSet resultSet = getResultSet();
            if (resultSet == null) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NO_RESULT_SET));
            return resultSet;
        }

        public ResultSet executeQuery() throws SQLException {
            return executeQuery(getPreparedSqlWithParams());
        }

        public int executeUpdate(String sql) throws SQLException {
            run(sql);
            return results.isEmpty() ? 0 : (int) results.getFirst().getAffectedRows();
        }

        public int executeUpdate() throws SQLException {
            return executeUpdate(getPreparedSqlWithParams());
        }

        public ResultSet getResultSet() {
            if (!hasCurrentResultSet()) return null;
            return httpTunnelProxyComponent.getProxy(ResultSet.class, HttpTunnelResultSetHandler.getInstance(results.get(resultIndex), maxRows));
        }

        public int getUpdateCount() {
            if (resultIndex >= results.size() || results.get(resultIndex).hasResultSet()) return -1;
            return (int) results.get(resultIndex).getAffectedRows();
        }

        public boolean getMoreResults() {
            resultIndex++;
            return hasCurrentResultSet();
        }

        public void setMaxRows(int maxRows) {
            this.maxRows = Math.max(0, maxRows);
        }

        public int getMaxRows() {
            return maxRows;
        }

        public void setQueryTimeout(int seconds) {
        }

        public void setFetchSize(int rows) {
        }

        public void cancel() {
            httpTunnelClientComponent.cancel();
        }

        public void close() {
            isStatementClosed = true;
        }

        public boolean isClosed() {
            return isStatementClosed;
        }

        public java.sql.SQLWarning getWarnings() {
            return null;
        }

        public void clearWarnings() {
        }

        public void setObject(int index, Object value) {
            params.put(index, value);
        }

        public void setObject(int index, Object value, int sqlType) {
            params.put(index, value);
        }

        public void setString(int index, String value) {
            params.put(index, value);
        }

        public void setInt(int index, int value) {
            params.put(index, value);
        }

        public void setLong(int index, long value) {
            params.put(index, value);
        }

        public void setBoolean(int index, boolean value) {
            params.put(index, value);
        }

        public void setBigDecimal(int index, BigDecimal value) {
            params.put(index, value);
        }

        public void setBytes(int index, byte[] value) {
            params.put(index, value);
        }

        public void setNull(int index, int sqlType) {
            params.put(index, null);
        }

        public void clearParameters() {
            params.clear();
        }

        private void run(String sql) throws SQLException {
            results = HttpTunnelSessionComponent.this.execute(sql);
            resultIndex = 0;
        }

        private boolean hasCurrentResultSet() {
            return resultIndex < results.size() && results.get(resultIndex).hasResultSet();
        }

        private String getPreparedSqlWithParams() throws SQLException {
            if (preparedSql == null) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NOT_A_PREPARED_STATEMENT));
            List<Object> orderedParams = new ArrayList<>(params.values());
            try {
                return parameterInliner.getInlined(preparedSql, orderedParams);
            }
            catch (IllegalArgumentException e) {
                throw new SQLException(e.getMessage(), e);
            }
        }
    }
}
