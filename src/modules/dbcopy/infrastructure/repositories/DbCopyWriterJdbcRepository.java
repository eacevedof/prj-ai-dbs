package modules.dbcopy.infrastructure.repositories;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.infrastructure.repositories.AbstractJdbcRepository;

import modules.connections.infrastructure.components.httptunnel.HttpTunnelSessionComponent;

import modules.dbcopy.domain.enums.DbCopyConfigEnum;
import modules.dbcopy.domain.entities.PortableColumnEntity;
import modules.dbcopy.domain.services.BulkInsertBuffer;
import modules.dbcopy.domain.services.PortableCopySqlBuilder;

/**
 * Copia entre motores: las escrituras en el destino (cualquier motor SQL) sobre una sesion propia. El SQL lo compone
 * este repositorio con PortableCopySqlBuilder: el servicio solo pasa nombres, columnas y filas (como el par MySQL). En
 * MySQL la sesion lleva los SET de la copia (sin modo estricto, sin que un 0 se convierta en el siguiente
 * AUTO_INCREMENT, UTC); por el tunel van delante de cada lote.
 */
public final class DbCopyWriterJdbcRepository extends AbstractJdbcRepository {

    private final HttpTunnelSessionComponent httpTunnelSessionComponent;
    private final SqlDialect targetDialect;
    private final boolean isMysql;
    private final PortableCopySqlBuilder portableCopySqlBuilder;

    /**
     * sourceEngine: el motor del origen (los tipos y literales salen de sus columnas); targetEngine: el de esta sesion.
     */
    private DbCopyWriterJdbcRepository(Connection pdo, String sourceEngine, String targetEngine) throws SQLException {
        super(pdo, targetEngine);
        this.httpTunnelSessionComponent = pdo.isWrapperFor(HttpTunnelSessionComponent.class) ? pdo.unwrap(HttpTunnelSessionComponent.class) : null;
        this.targetDialect = SqlDialect.getInstance(targetEngine);
        this.isMysql = targetDialect.isMysql();
        this.portableCopySqlBuilder = PortableCopySqlBuilder.getInstance(sourceEngine, targetEngine, httpTunnelSessionComponent != null);
    }

    public static DbCopyWriterJdbcRepository getInstance(Connection pdo, String sourceEngine, String targetEngine) throws SQLException {
        return new DbCopyWriterJdbcRepository(pdo, sourceEngine, targetEngine);
    }

    /**
     * Por el tunel HTTP (los literales de SQLite cambian y no hay sesion entre peticiones).
     */
    public boolean isHttpTunnel() {
        return httpTunnelSessionComponent != null;
    }

    public void prepareSession() throws SQLException {
        if (!isMysql || httpTunnelSessionComponent != null) return;
        try (Statement statement = pdo.createStatement()) {
            for (String sessionSql : DbCopyConfigEnum.TARGET_SESSION_SQLS) {
                statement.execute(sessionSql);
            }
        }
    }

    /**
     * SQLite local: la BD destino nueva es el fichero sqlitePath, adjuntado a la sesion con ese nombre.
     */
    public void attachDatabase(String sqlitePath, String databaseName) throws SQLException {
        executeAlone(portableCopySqlBuilder.getAttachDatabaseSql(sqlitePath, databaseName));
    }

    /**
     * La BD destino que no existe (un esquema en PostgreSQL).
     * @throws modules.dbcopy.domain.exceptions.DbCopyException si el destino es SQLite (solo llega aqui por el tunel)
     */
    public void createDatabase(String databaseName) throws SQLException {
        executeAlone(portableCopySqlBuilder.getCreateDatabaseSql(databaseName));
    }

    public void dropTable(String databaseName, String tableName) throws SQLException {
        executeAlone(portableCopySqlBuilder.getDropTableSql(databaseName, tableName));
    }

    /**
     * targetTypes: el tipo de cada columna en el destino (PortableColumnMapper), en el mismo orden que columns.
     */
    public void createTable(
        String databaseName, String tableName, List<PortableColumnEntity> columns, List<String> targetTypes, List<String> primaryKeyColumns
    ) throws SQLException {
        executeAlone(portableCopySqlBuilder.getCreateTableSql(databaseName, tableName, columns, targetTypes, primaryKeyColumns));
    }

    public void createIndex(String databaseName, String tableName, String indexName, boolean isUnique, List<String> columnNames) throws SQLException {
        executeAlone(portableCopySqlBuilder.getCreateIndexSql(databaseName, tableName, indexName, isUnique, columnNames));
    }

    /**
     * Una pagina de filas en INSERT de varias filas, sin pasar de maxStatementChars por sentencia. identityColumn: la
     * columna IDENTITY recien creada ("" si ninguna); en SQL Server sus valores necesitan IDENTITY_INSERT ON.
     * @throws modules.dbcopy.domain.exceptions.DbCopyException si un valor no vale para su tipo
     */
    public void insertRowsInBulk(
        String databaseName, String tableName, List<PortableColumnEntity> columns, String identityColumn, List<List<Object>> rows,
        int maxStatementChars
    ) throws SQLException {
        String insertPrefix = portableCopySqlBuilder.getInsertPrefix(databaseName, tableName, columns);
        insertRows(databaseName, tableName, columns, identityColumn, rows, BulkInsertBuffer.getBulkInstance(insertPrefix, maxStatementChars));
    }

    /**
     * Una pagina de filas, un INSERT por fila (sin "INSERT en bloque").
     * @throws modules.dbcopy.domain.exceptions.DbCopyException si un valor no vale para su tipo
     */
    public void insertRowsOneByOne(
        String databaseName, String tableName, List<PortableColumnEntity> columns, String identityColumn, List<List<Object>> rows
    ) throws SQLException {
        String insertPrefix = portableCopySqlBuilder.getInsertPrefix(databaseName, tableName, columns);
        insertRows(databaseName, tableName, columns, identityColumn, rows, BulkInsertBuffer.getRowByRowInstance(insertPrefix));
    }

    /**
     * Al acabar la tabla: SQL Server deja IDENTITY_INSERT en OFF (solo una tabla por sesion puede tenerlo en ON) y
     * PostgreSQL pone la secuencia del IDENTITY al maximo copiado (los INSERT con valor no la mueven). copiedRows 0:
     * en PostgreSQL no hay nada que mover.
     */
    public void finishIdentity(String databaseName, String tableName, String identityColumn, long copiedRows) throws SQLException {
        if (identityColumn.isEmpty()) return;
        if (targetDialect.isMssql()) executeAlone(portableCopySqlBuilder.getIdentityInsertOffSql(databaseName, tableName));
        if (targetDialect.isPgsql() && copiedRows > 0) {
            executeAlone(portableCopySqlBuilder.getIdentityRestartSql(databaseName, tableName, identityColumn));
        }
    }

    private void insertRows(
        String databaseName, String tableName, List<PortableColumnEntity> columns, String identityColumn, List<List<Object>> rows,
        BulkInsertBuffer bulkInsertBuffer
    ) throws SQLException {
        for (List<Object> row : rows) {
            bulkInsertBuffer.add(portableCopySqlBuilder.getRowTuple(columns, row));
        }
        List<String> sessionSqls = !identityColumn.isEmpty() && targetDialect.isMssql()
            ? List.of(portableCopySqlBuilder.getIdentityInsertOnSql(databaseName, tableName))
            : List.of();
        executeInserts(sessionSqls, bulkInsertBuffer.getStatements());
    }

    /**
     * Una sentencia sola, fuera de transaccion (CREATE DATABASE de SQL Server no puede ir dentro de una).
     */
    private void executeAlone(String sql) throws SQLException {
        try (Statement statement = pdo.createStatement()) {
            statement.execute(sql);
        }
    }

    /**
     * Los INSERT de una pagina, con las sentencias de sesion que necesiten delante (SET IDENTITY_INSERT de SQL Server):
     * por JDBC en una transaccion; por el tunel en un lote, con los SET de MySQL delante.
     */
    private void executeInserts(List<String> sessionSqls, List<String> statements) throws SQLException {
        if (statements.isEmpty()) return;
        if (httpTunnelSessionComponent != null) {
            List<String> script = new ArrayList<>(isMysql ? DbCopyConfigEnum.TARGET_SESSION_SQLS : List.of());
            script.addAll(sessionSqls);
            script.addAll(statements);
            httpTunnelSessionComponent.executeBatch(script);
            return;
        }
        executeInTransaction(() -> {
            try (Statement statement = pdo.createStatement()) {
                for (String sql : sessionSqls) {
                    statement.execute(sql);
                }
                for (String sql : statements) {
                    statement.execute(sql);
                }
            }
            return statements.size();
        });
    }
}
