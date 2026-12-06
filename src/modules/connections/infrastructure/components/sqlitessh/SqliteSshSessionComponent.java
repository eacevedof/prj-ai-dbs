package modules.connections.infrastructure.components.sqlitessh;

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

import modules.shared.domain.services.SqlLiteralQuoter;
import modules.shared.domain.services.SqlScriptSplitter;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsMessageEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelMessageEnum;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResultSetHandler;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelMessageFormatter;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelProxyComponent;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;

/**
 * Una sesion contra un SQLite del servidor por SSH (sqlite3 en solo lectura), presentada como java.sql.Connection:
 * arbol, editor y pestaña Datos funcionan sin saber que no hay JDBC. Mismo molde que HttpTunnelSessionComponent, sin BD
 * recordada (siempre "main"), sin transacciones y sin lotes: cada sentencia es un canal exec del cliente. Solo se
 * implementa lo que usa aidbs; el resto lanza SQLFeatureNotSupportedException.
 */
public final class SqliteSshSessionComponent {

    private static final String MAIN_DATABASE = "main";

    private final SqliteSshClientComponent sqliteSshClientComponent;
    private final SqlLiteralQuoter sqlLiteralQuoter;
    private final HttpTunnelMessageFormatter httpTunnelMessageFormatter;
    private final HttpTunnelProxyComponent httpTunnelProxyComponent;
    private volatile boolean isClosed;

    private SqliteSshSessionComponent(SqliteSshClientComponent sqliteSshClientComponent) {
        this.sqliteSshClientComponent = sqliteSshClientComponent;
        this.sqlLiteralQuoter = SqlLiteralQuoter.getInstance(DbEngineEnum.SQLITE);
        this.httpTunnelMessageFormatter = HttpTunnelMessageFormatter.getInstance();
        this.httpTunnelProxyComponent = HttpTunnelProxyComponent.getInstance();
    }

    public static SqliteSshSessionComponent getInstance(SqliteSshClientComponent sqliteSshClientComponent) {
        return new SqliteSshSessionComponent(sqliteSshClientComponent);
    }

    /**
     * La sesion como java.sql.Connection. unwrap(SqliteSshSessionComponent.class) devuelve esta sesion.
     */
    public Connection getConnection() {
        return httpTunnelProxyComponent.getProxy(Connection.class, new ConnectionHandler());
    }

    private List<HttpTunnelResult> execute(String sql, int maxRows) throws SQLException {
        throwIfClosed();
        List<HttpTunnelResult> results = new ArrayList<>();
        for (String statement : SqlScriptSplitter.getInstance().getStatements(sql)) {
            results.add(sqliteSshClientComponent.execute(statement, maxRows));
        }
        return results;
    }

    private void throwIfClosed() throws SQLException {
        if (isClosed) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.SESSION_CLOSED));
    }

    public final class ConnectionHandler {

        public Statement createStatement() {
            return httpTunnelProxyComponent.getProxy(Statement.class, new StatementHandler(null));
        }

        public PreparedStatement prepareStatement(String sql) {
            return httpTunnelProxyComponent.getProxy(PreparedStatement.class, new StatementHandler(sql));
        }

        public void setCatalog(String databaseName) {
        }

        public String getCatalog() {
            return MAIN_DATABASE;
        }

        public void setSchema(String schemaName) {
        }

        public String getSchema() {
            return MAIN_DATABASE;
        }

        public boolean getAutoCommit() {
            return true;
        }

        public void setAutoCommit(boolean isAutoCommit) throws SQLException {
            if (!isAutoCommit) throw new SQLFeatureNotSupportedException(__(ConnectionsMessageEnum.SQLITE_SSH_READ_ONLY));
        }

        public void commit() {
        }

        public void rollback() {
        }

        public boolean isClosed() {
            return isClosed;
        }

        public boolean isValid(int timeoutSeconds) {
            return !isClosed && sqliteSshClientComponent.isConnected();
        }

        public void close() {
            isClosed = true;
            sqliteSshClientComponent.close();
        }

        public java.sql.SQLWarning getWarnings() {
            return null;
        }

        public void clearWarnings() {
        }

        public boolean isWrapperFor(Class<?> type) {
            return type == SqliteSshSessionComponent.class;
        }

        public <T> T unwrap(Class<T> type) throws SQLException {
            if (type == SqliteSshSessionComponent.class) return type.cast(SqliteSshSessionComponent.this);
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
            return 0;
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
            sqliteSshClientComponent.cancel();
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
            results = SqliteSshSessionComponent.this.execute(sql, maxRows);
            resultIndex = 0;
        }

        private boolean hasCurrentResultSet() {
            return resultIndex < results.size() && results.get(resultIndex).hasResultSet();
        }

        private String getPreparedSqlWithParams() throws SQLException {
            if (preparedSql == null) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NOT_A_PREPARED_STATEMENT));
            List<Object> orderedParams = new ArrayList<>(params.values());
            try {
                return sqlLiteralQuoter.getInlined(preparedSql, orderedParams);
            }
            catch (IllegalArgumentException e) {
                throw new SQLException(e.getMessage(), e);
            }
        }
    }
}
