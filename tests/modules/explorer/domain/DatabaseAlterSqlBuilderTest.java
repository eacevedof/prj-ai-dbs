package modules.explorer.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;

import testcase.AbstractTestCase;

import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.services.DatabaseAlterSqlBuilder;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * "Alter Database": solo lo que cambia y en el orden que cada motor necesita; lo que el servidor no da no se escribe.
 */
final class DatabaseAlterSqlBuilderTest extends AbstractTestCase {

    private final DatabaseAlterSqlBuilder databaseAlterSqlBuilder = DatabaseAlterSqlBuilder.getInstance(SqlDialect.MYSQL);

    @Test
    void testOnlyWhatChangesInTheRightOrder() {
        DatabaseOptionsEntity mysqlReadOnly = new DatabaseOptionsEntity("db_shop", true, "utf8mb4", true, "utf8mb4_0900_ai_ci", true, false, true, true, false, "", false, "");

        String nothing = databaseAlterSqlBuilder.getAlterSql(mysqlReadOnly, mysqlReadOnly.withEdited("utf8mb4", "utf8mb4_0900_ai_ci", false, true, "x", "root"));
        String writableLatin1 = databaseAlterSqlBuilder.getAlterSql(mysqlReadOnly, mysqlReadOnly.withEdited("latin1", "latin1_swedish_ci", true, false, "", ""));
        String onlyCollation = databaseAlterSqlBuilder.getAlterSql(mysqlReadOnly, mysqlReadOnly.withEdited("utf8mb4", "utf8mb4_bin", false, true, "", ""));

        assertEquals("", nothing);
        assertEquals("ALTER DATABASE `db_shop` READ ONLY = 0 CHARACTER SET = latin1 COLLATE = latin1_swedish_ci ENCRYPTION = 'Y'", writableLatin1);
        assertEquals("ALTER DATABASE `db_shop` CHARACTER SET = utf8mb4 COLLATE = utf8mb4_bin", onlyCollation);
    }

    @Test
    void testMariaDbCommentIsQuotedAndWrongNamesAreErrors() {
        DatabaseOptionsEntity mariaDb = new DatabaseOptionsEntity("db_shop", true, "utf8mb4", true, "utf8mb4_general_ci", false, false, false, false, true, "", false, "");

        String withComment = databaseAlterSqlBuilder.getAlterSql(mariaDb, mariaDb.withEdited("utf8mb4", "utf8mb4_general_ci", true, true, "it's the shop", ""));

        assertEquals("ALTER DATABASE `db_shop` COMMENT = 'it\\'s the shop'", withComment);
        DatabaseOptionsEntity wrongCharset = mariaDb.withEdited("utf8mb4; DROP", "utf8mb4_general_ci", false, false, "", "");
        assertEquals(List.of("utf8mb4; DROP"), databaseAlterSqlBuilder.getInvalidNames(wrongCharset));
        assertThrows(ExplorerException.class, () -> databaseAlterSqlBuilder.getAlterStatements(mariaDb, wrongCharset));
    }

    @Test
    void testPostgresqlChangesTheOwnerAndTheCommentOfTheSchema() {
        DatabaseAlterSqlBuilder pgsqlBuilder = DatabaseAlterSqlBuilder.getInstance(SqlDialect.PGSQL);
        DatabaseOptionsEntity schema = new DatabaseOptionsEntity("sales", false, "", false, "", false, false, false, false, true, "old", true, "postgres");

        List<String> ownerAndComment = pgsqlBuilder.getAlterStatements(schema, schema.withEdited("utf8", "x", true, true, "it's sales", "app role"));
        List<String> withoutComment = pgsqlBuilder.getAlterStatements(schema, schema.withEdited("", "", false, false, "", "postgres"));
        List<String> nothing = pgsqlBuilder.getAlterStatements(schema, schema.withEdited("", "", false, false, "old", "postgres"));

        assertEquals(List.of(
            "ALTER SCHEMA \"sales\" OWNER TO \"app role\"",
            "COMMENT ON SCHEMA \"sales\" IS 'it''s sales'"
        ), ownerAndComment);
        assertEquals(List.of("COMMENT ON SCHEMA \"sales\" IS NULL"), withoutComment);
        assertEquals(List.of(), nothing);
    }

    @Test
    void testSqlServerChangesTheCollationAloneInTheDatabaseAndReadOnlyLast() {
        DatabaseAlterSqlBuilder mssqlBuilder = DatabaseAlterSqlBuilder.getInstance(SqlDialect.MSSQL);
        DatabaseOptionsEntity database = new DatabaseOptionsEntity("db_shop", false, "", true, "SQL_Latin1_General_CP1_CI_AS", false, false, true, false, false, "", false, "");

        List<String> collationAndReadOnly = mssqlBuilder.getAlterStatements(database, database.withEdited("", "Modern_Spanish_CI_AS", false, true, "", ""));
        List<String> writableAgain = mssqlBuilder.getAlterStatements(
            database.withEdited("", "SQL_Latin1_General_CP1_CI_AS", false, true, "", ""), database
        );

        assertEquals(List.of(
            "USE [master]",
            "ALTER DATABASE [db_shop] SET SINGLE_USER WITH ROLLBACK IMMEDIATE",
            "BEGIN TRY ALTER DATABASE [db_shop] COLLATE Modern_Spanish_CI_AS; END TRY BEGIN CATCH ALTER DATABASE [db_shop] SET MULTI_USER; THROW; END CATCH",
            "ALTER DATABASE [db_shop] SET MULTI_USER",
            "ALTER DATABASE [db_shop] SET READ_ONLY WITH ROLLBACK IMMEDIATE"
        ), collationAndReadOnly);
        assertEquals(List.of("ALTER DATABASE [db_shop] SET READ_WRITE WITH ROLLBACK IMMEDIATE"), writableAgain);
    }

    @Test
    void testSqliteHasNoDatabaseOptions() {
        DatabaseAlterSqlBuilder sqliteBuilder = DatabaseAlterSqlBuilder.getInstance(SqlDialect.SQLITE);
        DatabaseOptionsEntity main = new DatabaseOptionsEntity("main", false, "", false, "", false, false, false, false, false, "", false, "");

        assertFalse(sqliteBuilder.isSupported());
        assertEquals(List.of(), sqliteBuilder.getAlterStatements(main, main));
    }
}
