package modules.explorer.domain.services;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;
import modules.shared.domain.services.SqlLiteralQuoter;

/**
 * "Vaciar tabla" del arbol: borra todas las filas y deja la tabla. TRUNCATE TABLE en MySQL/MariaDB y SQL Server (que
 * reinician el contador); en PostgreSQL con RESTART IDENTITY para que haga lo mismo; SQLite no tiene TRUNCATE: DELETE
 * sin WHERE (su optimizacion de truncado) y, si la tabla es AUTOINCREMENT, el borrado de su fila de sqlite_sequence
 * para reiniciar el contador como los demas motores.
 */
public final class TableTruncateSqlBuilder {

    private static final String AUTOINCREMENT_KEYWORD = "AUTOINCREMENT";
    private static final String SQLITE_SEQUENCE_TABLE = "sqlite_sequence";
    private static final String SQLITE_SEQUENCE_NAME_COLUMN = "name";

    private final String dbEngine;
    private final SqlIdentifierQuoter sqlIdentifierQuoter;

    private TableTruncateSqlBuilder(String dbEngine) {
        this.dbEngine = dbEngine;
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(dbEngine);
    }

    public static TableTruncateSqlBuilder getInstance(String dbEngine) {
        return new TableTruncateSqlBuilder(dbEngine);
    }

    public String getTruncateSql(String databaseName, String tableName) {
        String quotedTable = sqlIdentifierQuoter.getQuoted(databaseName, tableName);
        return switch (dbEngine) {
            case SqlDialect.SQLITE -> "DELETE FROM " + quotedTable;
            case SqlDialect.PGSQL -> "TRUNCATE TABLE " + quotedTable + " RESTART IDENTITY";
            default -> "TRUNCATE TABLE " + quotedTable;
        };
    }

    /**
     * Solo SQLite: una tabla con AUTOINCREMENT tiene su contador en sqlite_sequence (que existe si hay alguna asi).
     */
    public boolean isAutoincrementTable(String createStatement) {
        return createStatement.toUpperCase().contains(AUTOINCREMENT_KEYWORD);
    }

    /**
     * Solo SQLite: deja el contador de AUTOINCREMENT de la tabla como en una tabla nueva.
     */
    public String getResetAutoincrementSql(String databaseName, String tableName) {
        return "DELETE FROM " + sqlIdentifierQuoter.getQuoted(databaseName, SQLITE_SEQUENCE_TABLE)
            + " WHERE " + SQLITE_SEQUENCE_NAME_COLUMN + " = " + SqlLiteralQuoter.getInstance(dbEngine).getLiteral(tableName);
    }
}
