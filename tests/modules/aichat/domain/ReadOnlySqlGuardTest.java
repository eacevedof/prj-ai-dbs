package modules.aichat.domain;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.DbEngineEnum;

import modules.aichat.domain.services.ReadOnlySqlGuard;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * El clasificador del SQL del chat con IA (feature 54): una sola sentencia y, de ella, si es seguro que solo lee. Lo que
 * no es lectura segura va al permiso de escritura, asi que aqui cada duda cuenta como escritura.
 */
final class ReadOnlySqlGuardTest extends AbstractTestCase {

    @Test
    void testPlainReadStatementsAreReadInEveryDialect() {
        for (String dbEngine : new String[]{"mysql", "pgsql", "sqlite", "mssql"}) {
            ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance(dbEngine);
            assertRead(guard, "SELECT * FROM orders");
            assertRead(guard, "select id from orders where id = 1");
            assertRead(guard, "SELECT 1;");
            assertRead(guard, "WITH x AS (SELECT 1) SELECT * FROM x");
            assertRead(guard, "EXPLAIN SELECT * FROM orders");
            assertRead(guard, "SELECT name FROM users ORDER BY id DESC");
        }
    }

    @Test
    void testMetadataStatementsAreReadPerEngine() {
        assertRead(ReadOnlySqlGuard.getInstance("mysql"), "SHOW TABLES");
        assertRead(ReadOnlySqlGuard.getInstance("mysql"), "DESCRIBE orders");
        assertRead(ReadOnlySqlGuard.getInstance("mysql"), "DESC orders");
        assertRead(ReadOnlySqlGuard.getInstance("pgsql"), "VALUES (1), (2)");
        assertRead(ReadOnlySqlGuard.getInstance("sqlite"), "PRAGMA table_info(orders)");
        assertRead(ReadOnlySqlGuard.getInstance("mssql"), "SELECT TOP 5 * FROM orders");
    }

    @Test
    void testWriteWordsInsideLiteralsCommentsAndQuotedNamesDoNotCount() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("mysql");
        assertRead(guard, "SELECT 'DELETE' AS word FROM t");
        assertRead(guard, "SELECT * FROM t WHERE x = 'a;b'");
        assertRead(guard, "/* DROP */ SELECT 1");
        assertRead(guard, "-- DELETE it\nSELECT 1");
        assertRead(guard, "SELECT `update` FROM t");
        assertRead(guard, "SELECT created_at FROM t");
        assertRead(ReadOnlySqlGuard.getInstance("mssql"), "SELECT [delete] FROM t");
        assertRead(ReadOnlySqlGuard.getInstance("sqlite"), "SELECT [update], `drop` FROM t");
        assertRead(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT \"update\" FROM t");
    }

    @Test
    void testAQuotedFunctionNameIsStillTheFunction() {
        ReadOnlySqlGuard pgsql = ReadOnlySqlGuard.getInstance("pgsql");
        assertWrite(pgsql, "SELECT pg_catalog.\"set_config\"('default_transaction_read_only','off',false)");
        assertWrite(pgsql, "SELECT \"nextval\"('s')");
        assertWrite(pgsql, "SELECT \"pg_terminate_backend\" (1)");
        assertWrite(ReadOnlySqlGuard.getInstance("sqlite"), "SELECT \"load_extension\"('x')");
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "SELECT [xp_cmdshell]('dir')");
        assertRead(pgsql, "SELECT \"update\" FROM t");
    }

    @Test
    void testReplaceFunctionIsReadAndReplaceIntoAndNextvalAreNot() {
        assertRead(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT REPLACE(name,'a','b') FROM t");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT nextval('s')");
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "REPLACE INTO t VALUES (1)");
    }

    @Test
    void testEmptyOrCommentOnlyTextIsRejected() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("mysql");
        assertRejected(guard, "");
        assertRejected(guard, "   ");
        assertRejected(guard, "-- only a comment");
        assertRejected(guard, "/* only a comment */");
    }

    @Test
    void testMoreThanOneStatementIsRejectedEvenIfAllAreWrites() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("mysql");
        assertRejected(guard, "SELECT 1; SELECT 2");
        assertRejected(guard, "SELECT 1 FROM t; DROP TABLE t");
        assertRejected(guard, "DELETE FROM a; DELETE FROM b");
        guard.failIfNotOneStatement("DELETE FROM a WHERE id = 1");
    }

    @Test
    void testWriteStatementsAreWritesByTheirFirstWord() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("mysql");
        assertWrite(guard, "DELETE FROM orders");
        assertWrite(guard, "INSERT INTO t VALUES (1)");
        assertWrite(guard, "UPDATE t SET a = 1 WHERE id = 1");
        assertWrite(guard, "DROP TABLE orders");
        assertWrite(guard, "CALL proc()");
    }

    @Test
    void testWriteWordsHiddenInsideAReadAreWrites() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("pgsql");
        assertWrite(guard, "WITH x AS (DELETE FROM t RETURNING *) SELECT * FROM x");
        assertWrite(guard, "SELECT 1\n-- ok\nDELETE FROM t");
        assertWrite(guard, "SELECT * FROM t FOR UPDATE");
        assertWrite(guard, "SELECT * FROM t FOR NO KEY UPDATE");
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT * FROM t LOCK IN SHARE MODE");
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT * FROM t INTO OUTFILE '/tmp/x'");
    }

    @Test
    void testFunctionsThatWriteOrReadOutsideAreWrites() {
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT LOAD_FILE('/etc/passwd')");
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT SLEEP(10)");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT pg_read_file('x')");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT pg_terminate_backend(1)");
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "EXEC xp_cmdshell 'dir'");
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "SELECT * FROM OPENROWSET('x', 'y', 'z')");
    }

    @Test
    void testEveryPostgresAdvisoryLockVariantIsAWrite() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("pgsql");
        assertWrite(guard, "SELECT pg_advisory_lock(42)");
        assertWrite(guard, "SELECT pg_try_advisory_lock(42)");
        assertWrite(guard, "SELECT pg_advisory_lock_shared(42)");
        assertWrite(guard, "SELECT pg_try_advisory_xact_lock(42)");
        assertWrite(guard, "SELECT pg_sleep_for('1 hour')");
    }

    @Test
    void testSequenceAdvancingAndSqlRunningFunctionsAreWrites() {
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "SELECT NEXT VALUE FOR seq_orders");
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "SELECT next   value\nfor seq_orders");
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT NEXT VALUE FOR seq_orders");
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("pgsql");
        assertWrite(guard, "SELECT query_to_xml('DELETE FROM t RETURNING 1', true, false, '')");
        assertWrite(guard, "SELECT table_to_xml('t', true, false, '')");
        assertWrite(guard, "SELECT cursor_to_xml('c', 10, true, false, '')");
        assertWrite(guard, "SELECT query_to_xml_and_xmlschema('SELECT 1', true, false, '')");
        assertWrite(guard, "SELECT pg_stat_reset()");
        assertWrite(guard, "SELECT pg_stat_reset_shared('bgwriter')");
        assertWrite(guard, "SELECT pg_switch_wal()");
        assertRead(guard, "SELECT next_value, value FROM seq_table");
    }

    @Test
    void testAdministrationStatementsHiddenInAReadAreWrites() {
        ReadOnlySqlGuard mssql = ReadOnlySqlGuard.getInstance(DbEngineEnum.MSSQL);
        for (String word : new String[]{"BACKUP", "RESTORE", "SHUTDOWN", "KILL", "DBCC", "RECONFIGURE", "DENY", "WRITETEXT", "UPDATETEXT", "CHECKPOINT"}) {
            assertWrite(mssql, "SELECT 1 " + word + " x");
            assertWrite(ReadOnlySqlGuard.getInstance(DbEngineEnum.MYSQL), "SELECT 1 " + word.toLowerCase() + " x");
        }
        assertRead(mssql, "SELECT backup_date, kill_count FROM t");
        assertRead(mssql, "SELECT 'KILL' AS word FROM t");
    }

    @Test
    void testPragmaIsReadOnlyWithoutAssignmentOrWithAReadArgument() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("sqlite");
        assertRead(guard, "PRAGMA table_info(t)");
        assertRead(guard, "PRAGMA main.index_list(t)");
        assertRead(guard, "PRAGMA journal_mode");
        assertWrite(guard, "PRAGMA journal_mode = WAL");
        assertWrite(guard, "PRAGMA query_only = OFF");
        assertWrite(guard, "PRAGMA query_only(0)");
        assertWrite(guard, "PRAGMA foreign_keys(0)");
        assertWrite(guard, "PRAGMA writable_schema(1)");
    }

    @Test
    void testExplainAnalyzeIsAWrite() {
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "EXPLAIN ANALYZE SELECT 1");
    }

    @Test
    void testABackslashOutsideMysqlEscapingCannotHideAWrite() {
        // en SQL Server y PostgreSQL '\' es una cadena completa: el DELETE se ejecuta
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "WITH c AS (SELECT '\\' AS x) DELETE FROM users WHERE '1'='1'");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "WITH c AS (SELECT '\\' AS x) DELETE FROM users WHERE '1'='1'");
        assertWrite(ReadOnlySqlGuard.getInstance("sqlite"), "WITH c AS (SELECT '\\' AS x) DELETE FROM users WHERE '1'='1'");
        // y en MySQL con NO_BACKSLASH_ESCAPES pasa lo mismo: una barra nunca es lectura segura
        assertWrite(ReadOnlySqlGuard.getInstance("mysql"), "SELECT '\\' INTO OUTFILE '/tmp/x' -- '");
    }

    @Test
    void testAHashOutsideMysqlIsNotAComment() {
        assertWrite(ReadOnlySqlGuard.getInstance("mssql"), "WITH c AS (SELECT 1 AS [x#]) DELETE FROM users");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT 1 # 2, nextval('s')");
        assertRead(ReadOnlySqlGuard.getInstance("mssql"), "SELECT * FROM #tmp");
    }

    @Test
    void testDollarQuotedStringsAndBacktickTricksAreWrites() {
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT $$'$$, nextval('s')");
        assertWrite(ReadOnlySqlGuard.getInstance("pgsql"), "SELECT $tag$ x $tag$");
        assertWrite(ReadOnlySqlGuard.getInstance("sqlite"), "WITH c AS (SELECT 1 AS `'`) DELETE FROM t WHERE '1'='1'");
    }

    @Test
    void testMysqlExecutableCommentsAreWrites() {
        ReadOnlySqlGuard guard = ReadOnlySqlGuard.getInstance("mysql");
        assertWrite(guard, "SELECT 1 /*!50000 INTO OUTFILE '/var/lib/mysql-files/x' */");
        assertWrite(guard, "SELECT 1 /*! , SLEEP(3600), GET_LOCK('a',0) */");
        assertWrite(guard, "SELECT * FROM t /*! FOR UPDATE */");
        assertWrite(guard, "SELECT 1 /*M! , SLEEP(5) */");
        assertRead(guard, "SELECT /*+ MAX_EXECUTION_TIME(1000) */ * FROM t");
    }

    // el SQL va en el valor comparado: si falla, el mensaje dice cual
    private void assertRead(ReadOnlySqlGuard guard, String sql) {
        guard.failIfNotOneStatement(sql);
        assertEquals(sql + " -> read", sql + (guard.isReadOnly(sql) ? " -> read" : " -> write"));
    }

    private void assertWrite(ReadOnlySqlGuard guard, String sql) {
        guard.failIfNotOneStatement(sql);
        assertEquals(sql + " -> write", sql + (guard.isReadOnly(sql) ? " -> read" : " -> write"));
    }

    private void assertRejected(ReadOnlySqlGuard guard, String sql) {
        AiChatException exception = assertThrows(AiChatException.class, () -> guard.failIfNotOneStatement(sql));
        assertEquals(400, exception.getCode());
    }
}
