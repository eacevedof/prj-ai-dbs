package modules.connections.infrastructure.components.httptunnel;

import java.math.BigDecimal;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.SQLWarning;
import java.sql.Types;
import java.util.List;

/**
 * Un result set del tunel HTTP como java.sql.ResultSet (por HttpTunnelProxyComponent): las celdas llegan en bytes y
 * se leen como texto, numero o binario segun el tipo literal de SQLyog. Solo lo que usa aidbs.
 */
public final class HttpTunnelResultSetHandler {

    private final HttpTunnelResult result;
    private final List<List<byte[]>> rows;
    private final int[] sqlTypes;
    private int rowIndex = -1;
    private boolean wasNull;
    private boolean isResultSetClosed;
    private final HttpTunnelCellDecoder httpTunnelCellDecoder;
    private final HttpTunnelMessageFormatter httpTunnelMessageFormatter;
    private final HttpTunnelProxyComponent httpTunnelProxyComponent;

    private HttpTunnelResultSetHandler(HttpTunnelResult result, int maxRows) {
        this.httpTunnelMessageFormatter = HttpTunnelMessageFormatter.getInstance();
        this.httpTunnelProxyComponent = HttpTunnelProxyComponent.getInstance();
        this.httpTunnelCellDecoder = HttpTunnelCellDecoder.getInstance();
        this.result = result;
        this.rows = maxRows > 0 && result.getRows().size() > maxRows ? result.getRows().subList(0, maxRows) : result.getRows();
        this.sqlTypes = new int[result.getColumnNames().size()];
        for (int i = 0; i < sqlTypes.length; i++) {
            sqlTypes[i] = getSqlType(result.getColumnTypes().get(i), i);
        }
    }

    /**
     * maxRows > 0: como mucho esas filas (Statement.setMaxRows).
     */
    public static HttpTunnelResultSetHandler getInstance(HttpTunnelResult result, int maxRows) {
        return new HttpTunnelResultSetHandler(result, maxRows);
    }

    public boolean next() {
        if (rowIndex + 1 >= rows.size()) {
            rowIndex = rows.size();
            return false;
        }
        rowIndex++;
        return true;
    }

    public String getString(int columnIndex) throws SQLException {
        return httpTunnelCellDecoder.getText(getCell(columnIndex));
    }

    public String getString(String columnLabel) throws SQLException {
        return getString(findColumn(columnLabel));
    }

    public byte[] getBytes(int columnIndex) throws SQLException {
        return getCell(columnIndex);
    }

    public byte[] getBytes(String columnLabel) throws SQLException {
        return getBytes(findColumn(columnLabel));
    }

    /**
     * Enteros como Long, binarios como byte[] y el resto como texto (lo que da el tunel).
     */
    public Object getObject(int columnIndex) throws SQLException {
        byte[] cell = getCell(columnIndex);
        if (cell == null) return null;
        int sqlType = sqlTypes[columnIndex - 1];
        if (sqlType == Types.BINARY || sqlType == Types.VARBINARY || sqlType == Types.LONGVARBINARY) return cell;
        String text = httpTunnelCellDecoder.getText(cell);
        if (sqlType == Types.TINYINT || sqlType == Types.SMALLINT || sqlType == Types.INTEGER || sqlType == Types.BIGINT) {
            try {
                return Long.parseLong(text);
            }
            catch (NumberFormatException e) {
                return text;
            }
        }
        return text;
    }

    public Object getObject(String columnLabel) throws SQLException {
        return getObject(findColumn(columnLabel));
    }

    /**
     * PDO (mysqlnd) ya da un BIT en decimal ("5" para b'101'); si llegara en bytes, se leen en big-endian.
     */
    public long getLong(int columnIndex) throws SQLException {
        byte[] cell = getCell(columnIndex);
        if (cell == null) return 0;
        String text = httpTunnelCellDecoder.getText(cell).trim();
        try {
            return new BigDecimal(text).longValue();
        }
        catch (NumberFormatException e) {
            if (sqlTypes[columnIndex - 1] != Types.BIT) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NOT_A_NUMBER_X, text));
            long bits = 0;
            for (byte bitByte : cell) bits = (bits << 8) | (bitByte & 0xFF);
            return bits;
        }
    }

    public long getLong(String columnLabel) throws SQLException {
        return getLong(findColumn(columnLabel));
    }

    public int getInt(int columnIndex) throws SQLException {
        return (int) getLong(columnIndex);
    }

    public int getInt(String columnLabel) throws SQLException {
        return getInt(findColumn(columnLabel));
    }

    public boolean getBoolean(int columnIndex) throws SQLException {
        return getLong(columnIndex) != 0;
    }

    public boolean wasNull() {
        return wasNull;
    }

    public int findColumn(String columnLabel) throws SQLException {
        for (int i = 0; i < result.getColumnNames().size(); i++) {
            if (result.getColumnNames().get(i).equalsIgnoreCase(columnLabel)) return i + 1;
        }
        throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.COLUMN_X_NOT_FOUND, columnLabel));
    }

    public ResultSetMetaData getMetaData() {
        return httpTunnelProxyComponent.getProxy(ResultSetMetaData.class, HttpTunnelMetaDataHandler.getInstance(result, sqlTypes));
    }

    public void close() {
        isResultSetClosed = true;
    }

    public boolean isClosed() {
        return isResultSetClosed;
    }

    public SQLWarning getWarnings() {
        return null;
    }

    private byte[] getCell(int columnIndex) throws SQLException {
        if (rowIndex < 0 || rowIndex >= rows.size()) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.NO_CURRENT_ROW));
        List<byte[]> row = rows.get(rowIndex);
        if (columnIndex < 1 || columnIndex > sqlTypes.length) throw new SQLException(httpTunnelMessageFormatter.getMessage(HttpTunnelMessageEnum.COLUMN_INDEX_X_OUT_OF_RANGE, columnIndex));
        byte[] cell = columnIndex <= row.size() ? row.get(columnIndex - 1) : null;
        wasNull = cell == null;
        return cell;
    }

    /**
     * El tipo literal de SQLyog a java.sql.Types. PDO llama "blob" tambien a TEXT y "char"/"varchar" a BINARY y
     * VARBINARY: se decide por los datos, binario solo si algun valor no es UTF-8 valido.
     */
    private int getSqlType(String literalType, int columnIndex) {
        return switch (literalType) {
            case "tinyint" -> Types.TINYINT;
            case "shortint" -> Types.SMALLINT;
            case "int", "mediumint" -> Types.INTEGER;
            case "bigint" -> Types.BIGINT;
            case "float" -> Types.REAL;
            case "double" -> Types.DOUBLE;
            case "decimal", "newdecimal" -> Types.DECIMAL;
            case "bit" -> Types.BIT;
            case "timestamp", "datetime" -> Types.TIMESTAMP;
            case "date" -> Types.DATE;
            case "time" -> Types.TIME;
            case "year" -> Types.SMALLINT;
            case "json" -> Types.LONGVARCHAR;
            case "geometry" -> Types.BINARY;
            case "tinyblob", "mediumblob", "longblob", "blob" -> isUtf8Column(columnIndex) ? Types.LONGVARCHAR : Types.LONGVARBINARY;
            case "char", "enum", "set" -> isUtf8Column(columnIndex) ? Types.CHAR : Types.BINARY;
            default -> isUtf8Column(columnIndex) ? Types.VARCHAR : Types.VARBINARY;
        };
    }

    private boolean isUtf8Column(int columnIndex) {
        for (List<byte[]> row : rows) {
            byte[] cell = columnIndex < row.size() ? row.get(columnIndex) : null;
            if (cell != null && !httpTunnelCellDecoder.isUtf8(cell)) return false;
        }
        return true;
    }
}

