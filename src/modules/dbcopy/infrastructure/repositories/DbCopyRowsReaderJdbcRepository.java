package modules.dbcopy.infrastructure.repositories;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.infrastructure.components.sqltrace.SqlTraceComponent;
import modules.shared.infrastructure.repositories.AbstractJdbcRepository;

import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;
import modules.connections.infrastructure.components.httptunnel.HttpTunnelSessionComponent;

import modules.dbcopy.domain.enums.DbCopyConfigEnum;
import modules.dbcopy.domain.enums.DbCopyTypeFamilyEnum;
import modules.dbcopy.domain.entities.PortableColumnEntity;
import modules.dbcopy.domain.services.PortableCopySqlBuilder;

/**
 * Copia entre motores: las filas del origen (cualquier motor SQL) por paginas, sobre una sesion propia. Cada celda
 * llega como texto (getString) o, en las columnas binarias, como bytes: PortableCopySqlBuilder la convierte en el
 * literal del destino. Asi no importa que tipo Java de cada driver. El SELECT de cada pagina lo compone este
 * repositorio (con PortableCopySqlBuilder): el servicio pasa la tabla, sus columnas y por donde va. Por el tunel HTTP la pagina va en un lote (con la
 * zona horaria delante en MySQL, porque cada peticion es una sesion nueva).
 */
public final class DbCopyRowsReaderJdbcRepository extends AbstractJdbcRepository {

    private final HttpTunnelSessionComponent httpTunnelSessionComponent;
    private final boolean isMysql;
    private final PortableCopySqlBuilder portableCopySqlBuilder;

    private DbCopyRowsReaderJdbcRepository(Connection pdo, String dbEngine) throws SQLException {
        super(pdo, dbEngine);
        this.httpTunnelSessionComponent = pdo.isWrapperFor(HttpTunnelSessionComponent.class) ? pdo.unwrap(HttpTunnelSessionComponent.class) : null;
        this.isMysql = SqlDialect.getInstance(dbEngine).isMysql();
        // el SELECT solo usa el dialecto del origen: el destino no cuenta aqui
        this.portableCopySqlBuilder = PortableCopySqlBuilder.getInstance(dbEngine, dbEngine, false);
    }

    public static DbCopyRowsReaderJdbcRepository getInstance(Connection pdo, String dbEngine) throws SQLException {
        return new DbCopyRowsReaderJdbcRepository(pdo, dbEngine);
    }

    /**
     * MySQL: la zona horaria a UTC (un TIMESTAMP viaja como texto). Por el tunel va con cada pagina.
     */
    public void prepareSession() throws SQLException {
        if (!isMysql || httpTunnelSessionComponent != null) return;
        SqlTraceComponent.getInstance().addSql(DbCopyConfigEnum.SOURCE_SESSION_SQL);
        try (Statement statement = pdo.createStatement()) {
            statement.execute(DbCopyConfigEnum.SOURCE_SESSION_SQL);
        }
    }

    /**
     * Una pagina de filas, con las celdas en el orden de columns. keysetColumn (clave primaria de una sola columna
     * entera): las filas tras lastKeyValue; si no, por desplazamiento (offset). Los binarios llegan en bytes.
     */
    public List<List<Object>> getPageRows(
        String databaseName, String tableName, List<PortableColumnEntity> columns, List<String> primaryKeyColumns,
        String keysetColumn, String lastKeyValue, int limit, long offset
    ) throws SQLException {
        boolean[] binaryColumns = new boolean[columns.size()];
        for (int i = 0; i < columns.size(); i++) {
            binaryColumns[i] = DbCopyTypeFamilyEnum.BINARY.equals(columns.get(i).getFamily());
        }
        return getRows(
            portableCopySqlBuilder.getSelectPageSql(databaseName, tableName, columns, primaryKeyColumns, keysetColumn, lastKeyValue, limit, offset),
            binaryColumns
        );
    }

    /**
     * Las filas del SELECT de una pagina; binaryColumns[i]: la columna i se lee en bytes.
     */
    private List<List<Object>> getRows(String selectSql, boolean[] binaryColumns) throws SQLException {
        SqlTraceComponent sqlTraceComponent = SqlTraceComponent.getInstance();
        sqlTraceComponent.addSql(selectSql);
        List<List<Object>> rows = new ArrayList<>();
        if (httpTunnelSessionComponent != null) {
            List<String> batch = isMysql ? List.of(DbCopyConfigEnum.SOURCE_SESSION_SQL, selectSql) : List.of(selectSql);
            HttpTunnelResult httpTunnelResult = httpTunnelSessionComponent.executeBatch(batch);
            for (List<byte[]> tunnelRow : httpTunnelResult.getRows()) {
                List<Object> row = new ArrayList<>(binaryColumns.length);
                for (int i = 0; i < binaryColumns.length; i++) {
                    byte[] cell = tunnelRow.get(i);
                    row.add(cell == null || binaryColumns[i] ? cell : new String(cell, StandardCharsets.UTF_8));
                }
                rows.add(row);
            }
            sqlTraceComponent.addRowsCount(rows.size());
            return rows;
        }
        try (Statement statement = pdo.createStatement(); ResultSet resultSet = statement.executeQuery(selectSql)) {
            while (resultSet.next()) {
                List<Object> row = new ArrayList<>(binaryColumns.length);
                for (int i = 0; i < binaryColumns.length; i++) {
                    row.add(binaryColumns[i] ? resultSet.getBytes(i + 1) : resultSet.getString(i + 1));
                }
                rows.add(row);
            }
        }
        sqlTraceComponent.addRowsCount(rows.size());
        return rows;
    }
}
