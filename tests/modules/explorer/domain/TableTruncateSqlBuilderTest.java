package modules.explorer.domain;

import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;

import testcase.AbstractTestCase;

import modules.explorer.domain.services.TableTruncateSqlBuilder;

/**
 * "Vaciar tabla": TRUNCATE en cada motor; PostgreSQL reinicia el contador como los demas y SQLite, que no tiene
 * TRUNCATE, borra con DELETE sin WHERE.
 */
final class TableTruncateSqlBuilderTest extends AbstractTestCase {

    @Test
    void testTruncateInEachEngine() {
        assertEquals("TRUNCATE TABLE `db_shop`.`orders`", TableTruncateSqlBuilder.getInstance(SqlDialect.MYSQL).getTruncateSql("db_shop", "orders"));
        assertEquals("TRUNCATE TABLE \"public\".\"orders\" RESTART IDENTITY", TableTruncateSqlBuilder.getInstance(SqlDialect.PGSQL).getTruncateSql("public", "orders"));
        assertEquals("TRUNCATE TABLE [db_shop].[sales].[orders]", TableTruncateSqlBuilder.getInstance(SqlDialect.MSSQL).getTruncateSql("db_shop", "sales.orders"));
        assertEquals("DELETE FROM \"orders\"", TableTruncateSqlBuilder.getInstance(SqlDialect.SQLITE).getTruncateSql("main", "orders"));
    }

    @Test
    void testSqliteResetsTheAutoincrementCounterOnlyForAutoincrementTables() {
        TableTruncateSqlBuilder tableTruncateSqlBuilder = TableTruncateSqlBuilder.getInstance(SqlDialect.SQLITE);
        assertEquals("DELETE FROM \"sqlite_sequence\" WHERE name = 'orders'", tableTruncateSqlBuilder.getResetAutoincrementSql("main", "orders"));
        assertEquals("DELETE FROM \"aux\".\"sqlite_sequence\" WHERE name = 'it''s'", tableTruncateSqlBuilder.getResetAutoincrementSql("aux", "it's"));
        assertTrue(tableTruncateSqlBuilder.isAutoincrementTable("CREATE TABLE t (id INTEGER PRIMARY KEY autoincrement)"));
        assertFalse(tableTruncateSqlBuilder.isAutoincrementTable("CREATE TABLE t (id INTEGER PRIMARY KEY)"));
    }
}
