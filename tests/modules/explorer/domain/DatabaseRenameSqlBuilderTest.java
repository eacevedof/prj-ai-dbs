package modules.explorer.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;

import testcase.AbstractTestCase;

import modules.explorer.domain.services.DatabaseRenameSqlBuilder;

/**
 * "Renombrar BD" sin copiar: ALTER SCHEMA en PostgreSQL; en SQL Server MODIFY NAME con la BD en exclusiva y vuelta a
 * MULTI_USER aunque falle. MySQL (volcado y carga, en dbcopy) y SQLite (main es fijo) no van por aqui.
 */
final class DatabaseRenameSqlBuilderTest extends AbstractTestCase {

    @Test
    void testPgsqlRenamesTheSchema() {
        assertEquals(List.of("ALTER SCHEMA \"sales\" RENAME TO \"sales_old\""),
            DatabaseRenameSqlBuilder.getInstance(SqlDialect.PGSQL).getRenameStatements("sales", "sales_old"));
    }

    @Test
    void testMssqlTakesTheDatabaseAloneAndGivesItBack() {
        assertEquals(List.of(
            "USE [master]",
            "ALTER DATABASE [shop] SET SINGLE_USER WITH ROLLBACK IMMEDIATE",
            "BEGIN TRY ALTER DATABASE [shop] MODIFY NAME = [shop2]; END TRY BEGIN CATCH ALTER DATABASE [shop] SET MULTI_USER; THROW; END CATCH",
            "ALTER DATABASE [shop2] SET MULTI_USER"
        ), DatabaseRenameSqlBuilder.getInstance(SqlDialect.MSSQL).getRenameStatements("shop", "shop2"));
    }

    @Test
    void testMysqlAndSqliteAreNotSupportedAndNamesAreChecked() {
        DatabaseRenameSqlBuilder pgsqlBuilder = DatabaseRenameSqlBuilder.getInstance(SqlDialect.PGSQL);

        assertFalse(DatabaseRenameSqlBuilder.getInstance(SqlDialect.MYSQL).isSupported());
        assertFalse(DatabaseRenameSqlBuilder.getInstance(SqlDialect.SQLITE).isSupported());
        assertEquals(List.of(), DatabaseRenameSqlBuilder.getInstance(SqlDialect.SQLITE).getRenameStatements("main", "other"));
        assertTrue(pgsqlBuilder.isValidName("db_shop-2$"));
        assertFalse(pgsqlBuilder.isValidName("db shop"));
        assertFalse(pgsqlBuilder.isValidName("x".repeat(64)));
    }
}
