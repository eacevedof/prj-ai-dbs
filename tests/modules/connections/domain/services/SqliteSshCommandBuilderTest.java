package modules.connections.domain.services;

import java.util.List;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlLiteralQuoter;

import testcase.AbstractTestCase;

/**
 * Lo unico que llega a un shell remoto: la linea de sqlite3 (solo la ruta, entre comillas simples), la entrada estandar
 * y el guard de las lineas que empiezan por punto.
 */
final class SqliteSshCommandBuilderTest extends AbstractTestCase {

    private final SqliteSshCommandBuilder sqliteSshCommandBuilder = SqliteSshCommandBuilder.getInstance();

    @Test
    void testPathGoesQuotedAndLiteralInTheRemoteCommand() {
        assertEquals("sqlite3 -readonly -safe -batch -bail -init /dev/null '/data/it db/o'\\''brien.sqlite'",
            sqliteSshCommandBuilder.getRemoteCommand("/data/it db/o'brien.sqlite"));
        assertEquals("sqlite3 -readonly -safe -batch -bail -init /dev/null '/d/$(id);`id` x.sqlite'",
            sqliteSshCommandBuilder.getRemoteCommand("/d/$(id);`id` x.sqlite"));
    }

    @Test
    void testInvalidRemotePathsAreRejected() {
        List<String> invalidPaths = List.of("", "rel/app.sqlite", "-x.sqlite", "/d/a\nb.sqlite", "/d/a\u007Fb", "/d/a\u0000b");
        for (String invalidPath : invalidPaths) {
            assertFalse(sqliteSshCommandBuilder.isValidRemotePath(invalidPath));
            assertThrows(IllegalArgumentException.class, () -> sqliteSshCommandBuilder.getRemoteCommand(invalidPath));
        }
        assertFalse(sqliteSshCommandBuilder.isValidRemotePath(null));
        assertTrue(sqliteSshCommandBuilder.isValidRemotePath("/data/it db/o'brien.sqlite"));
    }

    @Test
    void testStatementsWithDotLinesOrNulAreNotSafe() {
        List<String> unsafeStatements = List.of(".shell id", "-- x\n.shell touch /tmp/pwned", "SELECT 'a\n.b'",
            "SELECT 1;\r.tables", "SELECT 1\n \t.tables", "SELECT 1\u0000",
            "SELECT 1\n\f.tables", "SELECT 1\n\u000B.tables");
        for (String unsafeStatement : unsafeStatements) {
            assertFalse(sqliteSshCommandBuilder.isSafeStatement(unsafeStatement));
        }
        assertTrue(sqliteSshCommandBuilder.isSafeStatement("SELECT 1.5"));
        assertTrue(sqliteSshCommandBuilder.isSafeStatement("SELECT a.b FROM t a"));
        assertTrue(sqliteSshCommandBuilder.isSafeStatement("SELECT 1\nFROM t"));
    }

    @Test
    void testStdinCarriesTheStatementAndOnlyIfSafe() {
        assertEquals(".headers on\n.mode quote\n.timeout 5000\nSELECT 1\n;\n", sqliteSshCommandBuilder.getStdin("SELECT 1"));
        assertThrows(IllegalArgumentException.class, () -> sqliteSshCommandBuilder.getStdin(".tables"));
    }

    @Test
    void testSqlNeverGoesInTheRemoteCommand() {
        String statement = SqlLiteralQuoter.getInstance(SqlDialect.SQLITE)
            .getInlined("SELECT name FROM pragma_table_info(?, ?)", List.<Object>of("o'brien", "main"));
        String stdin = sqliteSshCommandBuilder.getStdin(statement);
        assertTrue(stdin.contains("'o''brien'"));
        assertFalse(stdin.contains("?"));
        assertFalse(sqliteSshCommandBuilder.getRemoteCommand("/x.sqlite").contains("pragma_table_info"));
    }

    @Test
    void testVersionIsReadAndChecked() {
        assertEquals("3.45.3", sqliteSshCommandBuilder.getVersion("3.45.3 2024-04-15 13:34:05 8653b7\n"));
        assertEquals("sqlite3 -version", sqliteSshCommandBuilder.getVersionCommand());
        for (String supported : List.of("3.37.0", "3.45.3", "4.0.0")) {
            assertTrue(sqliteSshCommandBuilder.isSupportedVersion(supported));
        }
        for (String notSupported : List.of("3.36.0", "3.7.17", "", "abc")) {
            assertFalse(sqliteSshCommandBuilder.isSupportedVersion(notSupported));
        }
    }
}
