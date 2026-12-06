package modules.connections.domain.services;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

/**
 * Cada salida de error de sqlite3 por SSH da su mensaje (los tests corren sin traduccion: sale la clave en ingles).
 */
final class SqliteSshErrorMapperTest extends AbstractTestCase {

    private static final String REMOTE_PATH = "/x.sqlite";

    private final SqliteSshErrorMapper sqliteSshErrorMapper = SqliteSshErrorMapper.getInstance();

    @Test
    void testMissingSqlite3() {
        assertTrue(sqliteSshErrorMapper.getMessage(127, "", REMOTE_PATH).contains("no sqlite3 in the PATH"));
        assertTrue(sqliteSshErrorMapper.getMessage(127, "sh: sqlite3: not found", REMOTE_PATH).contains("no sqlite3 in the PATH"));
        assertTrue(sqliteSshErrorMapper.getMessage(1, "bash: line 1: sqlite3: command not found", REMOTE_PATH)
            .contains("no sqlite3 in the PATH"));
    }

    @Test
    void testBusyDatabase() {
        String message = sqliteSshErrorMapper.getMessage(1, "Runtime error near line 4: database is locked (5)", REMOTE_PATH);
        assertTrue(message.contains("the database is busy, try again"));
    }

    @Test
    void testReadonlyDatabase() {
        String message = sqliteSshErrorMapper.getMessage(1, "Runtime error near line 4: attempt to write a readonly database (8)", REMOTE_PATH);
        assertTrue(message.contains("SQLite over SSH is read-only in this version"));
    }

    @Test
    void testOtherErrorKeepsTheServerTextAndTheFile() {
        String message = sqliteSshErrorMapper.getMessage(1, "Error: unable to open database \"/x.sqlite\": unable to open database file\n", REMOTE_PATH);
        assertTrue(message.contains("unable to open database file"));
        assertTrue(message.contains("(file: /x.sqlite)"));
        assertFalse(message.contains("\n"));
    }

    @Test
    void testEmptyErrorOutputGivesTheExitCode() {
        String message = sqliteSshErrorMapper.getMessage(2, "  ", REMOTE_PATH);
        assertTrue(message.contains("exit code 2"));
        assertTrue(message.contains(REMOTE_PATH));
    }

    @Test
    void testNoSuchTableIsNotTakenAsMissingSqlite3() {
        String message = sqliteSshErrorMapper.getMessage(1, "Parse error near line 4: no such table: nope", REMOTE_PATH);
        assertTrue(message.contains("no such table: nope"));
        assertFalse(message.contains("no sqlite3 in the PATH"));
    }

    @Test
    void testOldVersionMessage() {
        assertTrue(sqliteSshErrorMapper.getOldVersionMessage("3.36.0").contains("sqlite3 3.37 or later is required (found 3.36.0)"));
    }
}
