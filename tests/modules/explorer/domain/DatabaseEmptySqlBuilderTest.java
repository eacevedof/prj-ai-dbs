package modules.explorer.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;

import testcase.AbstractTestCase;

import modules.explorer.domain.services.DatabaseEmptySqlBuilder;

/**
 * "Vaciar BD": primero las vistas y despues las tablas, sin que las FK entre ellas estorben, con lo que pide cada motor.
 */
final class DatabaseEmptySqlBuilderTest extends AbstractTestCase {

    private static final List<String> TABLES = List.of("orders", "order_lines");
    private static final List<String> VIEWS = List.of("v_sales");

    @Test
    void testMysqlTurnsForeignKeyChecksOffWhileItDrops() {
        assertEquals(List.of(
            "SET FOREIGN_KEY_CHECKS = 0",
            "DROP VIEW `db_shop`.`v_sales`",
            "DROP TABLE `db_shop`.`orders`, `db_shop`.`order_lines`"
        ), DatabaseEmptySqlBuilder.getInstance(SqlDialect.MYSQL).getEmptyStatements("db_shop", TABLES, VIEWS, List.of(), List.of()));
        assertEquals(List.of("SET FOREIGN_KEY_CHECKS = 1"), DatabaseEmptySqlBuilder.getInstance(SqlDialect.MYSQL).getRestoreStatements(TABLES, VIEWS));
        assertEquals(List.of(), DatabaseEmptySqlBuilder.getInstance(SqlDialect.MYSQL).getRestoreStatements(List.of(), List.of()));
        assertEquals(List.of(), DatabaseEmptySqlBuilder.getInstance(SqlDialect.PGSQL).getRestoreStatements(TABLES, VIEWS));
    }

    @Test
    void testPostgresqlDropsWithCascade() {
        assertEquals(List.of(
            "DROP VIEW \"sales\".\"v_sales\" CASCADE",
            "DROP TABLE \"sales\".\"orders\", \"sales\".\"order_lines\" CASCADE"
        ), DatabaseEmptySqlBuilder.getInstance(SqlDialect.PGSQL).getEmptyStatements("sales", TABLES, VIEWS, List.of(), List.of()));
    }

    @Test
    void testPostgresqlDropsMaterializedViewsAndForeignTablesWithTheirOwnStatement() {
        assertEquals(List.of(
            "DROP VIEW \"sales\".\"v_sales\" CASCADE",
            "DROP MATERIALIZED VIEW \"sales\".\"m_totals\" CASCADE",
            "DROP FOREIGN TABLE \"sales\".\"f_remote\" CASCADE",
            "DROP TABLE \"sales\".\"orders\", \"sales\".\"order_lines\" CASCADE"
        ), DatabaseEmptySqlBuilder.getInstance(SqlDialect.PGSQL).getEmptyStatements("sales",
            List.of("orders", "f_remote", "order_lines"), List.of("v_sales", "m_totals"), List.of("f_remote"), List.of("m_totals")));
    }

    @Test
    void testSqlServerDropsViewsAndForeignKeysInsideTheDatabase() {
        List<String> statements = DatabaseEmptySqlBuilder.getInstance(SqlDialect.MSSQL).getEmptyStatements("db_shop", List.of("orders", "sales.lines"), VIEWS, List.of(), List.of());

        assertEquals(3, statements.size());
        assertEquals("EXEC [db_shop].sys.sp_executesql N'DROP VIEW [dbo].[v_sales]'", statements.get(0));
        assertTrue(statements.get(1).startsWith("EXEC [db_shop].sys.sp_executesql N'DECLARE @sql NVARCHAR(MAX) = N''''; SELECT @sql = @sql + N''ALTER TABLE '' + "));
        assertTrue(statements.get(1).endsWith("FROM sys.foreign_keys; EXEC sys.sp_executesql @sql'"));
        assertEquals("DROP TABLE [db_shop].[dbo].[orders], [db_shop].[sales].[lines]", statements.get(2));
    }

    @Test
    void testSqliteDropsOneObjectPerStatement() {
        assertEquals(List.of(
            "DROP VIEW \"v_sales\"",
            "DROP TABLE \"orders\"",
            "DROP TABLE \"order_lines\""
        ), DatabaseEmptySqlBuilder.getInstance(SqlDialect.SQLITE).getEmptyStatements("main", TABLES, VIEWS, List.of(), List.of()));
    }

    @Test
    void testAnEmptyDatabaseNeedsNoStatements() {
        assertEquals(List.of(), DatabaseEmptySqlBuilder.getInstance(SqlDialect.MYSQL).getEmptyStatements("db_shop", List.of(), List.of(), List.of(), List.of()));
        assertEquals(List.of(), DatabaseEmptySqlBuilder.getInstance(SqlDialect.MSSQL).getEmptyStatements("db_shop", List.of(), List.of(), List.of(), List.of()));
    }
}
