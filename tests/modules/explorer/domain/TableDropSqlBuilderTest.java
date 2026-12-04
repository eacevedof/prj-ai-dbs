package modules.explorer.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;

import testcase.AbstractTestCase;

import modules.explorer.domain.services.TableDropSqlBuilder;

/**
 * "Eliminar tabla(s)": varias tablas van en un solo DROP (en SQL Server, tras soltar las FK entre ellas); SQLite, una por sentencia.
 */
final class TableDropSqlBuilderTest extends AbstractTestCase {

    @Test
    void testSeveralTablesGoInOneStatement() {
        assertEquals(List.of("DROP TABLE `db_shop`.`orders`, `db_shop`.`order_lines`"),
            TableDropSqlBuilder.getInstance(SqlDialect.MYSQL).getDropStatements("db_shop", List.of("orders", "order_lines"), List.of()));
        assertEquals(List.of("DROP TABLE \"public\".\"orders\", \"public\".\"order_lines\""),
            TableDropSqlBuilder.getInstance(SqlDialect.PGSQL).getDropStatements("public", List.of("orders", "order_lines"), List.of()));
    }

    @Test
    void testSqlServerDropsTheForeignKeysBetweenTheChosenTablesFirst() {
        List<String> statements = TableDropSqlBuilder.getInstance(SqlDialect.MSSQL).getDropStatements("db_shop", List.of("sales.order_lines", "orders"), List.of());

        assertEquals(2, statements.size());
        assertTrue(statements.getFirst().startsWith("EXEC [db_shop].sys.sp_executesql N'DECLARE @sql"));
        assertTrue(statements.getFirst().contains("parent_object_id IN (OBJECT_ID(N''[sales].[order_lines]''), OBJECT_ID(N''[dbo].[orders]''))"));
        assertEquals("DROP TABLE [db_shop].[sales].[order_lines], [db_shop].[dbo].[orders]", statements.getLast());
        assertEquals(List.of("DROP TABLE [db_shop].[dbo].[orders]"),
            TableDropSqlBuilder.getInstance(SqlDialect.MSSQL).getDropStatements("db_shop", List.of("orders"), List.of()));
    }

    @Test
    void testSqliteDropsOneTablePerStatement() {
        assertEquals(List.of("DROP TABLE \"orders\"", "DROP TABLE \"order_lines\""),
            TableDropSqlBuilder.getInstance(SqlDialect.SQLITE).getDropStatements("main", List.of("orders", "order_lines"), List.of()));
    }

    @Test
    void testPostgresqlForeignTablesGoInTheirOwnDropForeignTable() {
        TableDropSqlBuilder tableDropSqlBuilder = TableDropSqlBuilder.getInstance(SqlDialect.PGSQL);

        assertEquals(List.of("DROP TABLE \"public\".\"orders\"", "DROP FOREIGN TABLE \"public\".\"f_remote\", \"public\".\"f_other\""),
            tableDropSqlBuilder.getDropStatements("public", List.of("orders", "f_remote", "f_other"), List.of("f_remote", "f_other")));
        assertEquals(List.of("DROP FOREIGN TABLE \"public\".\"f_remote\""),
            tableDropSqlBuilder.getDropStatements("public", List.of("f_remote"), List.of("f_remote")));
        assertEquals("DROP FOREIGN TABLE \"public\".\"f_remote\"", tableDropSqlBuilder.getDropSql("public", "f_remote", true));
        assertEquals("DROP TABLE \"public\".\"orders\"", tableDropSqlBuilder.getDropSql("public", "orders", false));
    }

    @Test
    void testOtherEnginesIgnoreTheForeignTableList() {
        assertEquals(List.of("DROP TABLE `db_shop`.`orders`"),
            TableDropSqlBuilder.getInstance(SqlDialect.MYSQL).getDropStatements("db_shop", List.of("orders"), List.of("orders")));
        assertEquals("DROP TABLE `db_shop`.`orders`", TableDropSqlBuilder.getInstance(SqlDialect.MYSQL).getDropSql("db_shop", "orders", true));
    }

    @Test
    void testNoTablesNoStatements() {
        assertEquals(List.of(), TableDropSqlBuilder.getInstance(SqlDialect.MYSQL).getDropStatements("db_shop", List.of(), List.of()));
    }
}
