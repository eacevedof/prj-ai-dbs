package modules.connections.infrastructure.components.httptunnel;

import java.sql.ResultSetMetaData;
import java.util.Locale;

/**
 * Los metadatos (columnas y tipos) de un result set del tunel HTTP como java.sql.ResultSetMetaData.
 */
public final class HttpTunnelMetaDataHandler {

    private final HttpTunnelResult result;
    private final int[] sqlTypes;

    private HttpTunnelMetaDataHandler(HttpTunnelResult result, int[] sqlTypes) {
        this.result = result;
        this.sqlTypes = sqlTypes;
    }

    public static HttpTunnelMetaDataHandler getInstance(HttpTunnelResult result, int[] sqlTypes) {
        return new HttpTunnelMetaDataHandler(result, sqlTypes);
    }

    public int getColumnCount() {
        return sqlTypes.length;
    }

    public String getColumnLabel(int columnIndex) {
        return result.getColumnNames().get(columnIndex - 1);
    }

    public String getColumnName(int columnIndex) {
        return getColumnLabel(columnIndex);
    }

    public int getColumnType(int columnIndex) {
        return sqlTypes[columnIndex - 1];
    }

    public String getColumnTypeName(int columnIndex) {
        return result.getColumnTypes().get(columnIndex - 1).toUpperCase(Locale.ROOT);
    }

    public int isNullable(int columnIndex) {
        return ResultSetMetaData.columnNullableUnknown;
    }
}

