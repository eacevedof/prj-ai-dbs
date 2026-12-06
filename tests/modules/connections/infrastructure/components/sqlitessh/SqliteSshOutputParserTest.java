package modules.connections.infrastructure.components.sqlitessh;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.List;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.connections.infrastructure.components.httptunnel.HttpTunnelResult;

/**
 * El lector de la salida de sqlite3 (.mode quote): tipos, comillas, blobs, NULL, limite de filas y salida truncada.
 */
final class SqliteSshOutputParserTest extends AbstractTestCase {

    private final SqliteSshOutputParser sqliteSshOutputParser = SqliteSshOutputParser.getInstance();

    private HttpTunnelResult parse(String output, int maxRows) throws IOException, SQLException {
        return sqliteSshOutputParser.getResult(new ByteArrayInputStream(output.getBytes(StandardCharsets.UTF_8)), maxRows);
    }

    private String text(byte[] cell) {
        return new String(cell, StandardCharsets.UTF_8);
    }

    @Test
    void testEmptyOutputHasNoColumnsNorRows() throws Exception {
        HttpTunnelResult result = parse("", 0);
        assertEquals(0, result.getColumnNames().size());
        assertEquals(0, result.getRows().size());
        assertTrue(result.hasResultSet());
    }

    @Test
    void testAllValueKinds() throws Exception {
        HttpTunnelResult result = parse(
            "'id','name','notes','avatar','score'\n1,'O''Brien','line1\nline2',X'00FF10',1.5\n2,'Ana',NULL,NULL,NULL\n", 0);
        assertEquals(List.of("id", "name", "notes", "avatar", "score"), result.getColumnNames());
        assertEquals(List.of("bigint", "varchar", "varchar", "blob", "double"), result.getColumnTypes());
        assertEquals(List.of("", "", "", "", ""), result.getColumnTables());
        assertEquals(2, result.getRows().size());
        List<byte[]> first = result.getRows().get(0);
        assertEquals("1", text(first.get(0)));
        assertEquals("O'Brien", text(first.get(1)));
        assertEquals("line1\nline2", text(first.get(2)));
        assertTrue(java.util.Arrays.equals(new byte[] {0x00, (byte) 0xFF, 0x10}, first.get(3)));
        assertEquals("1.5", text(first.get(4)));
        List<byte[]> second = result.getRows().get(1);
        assertEquals("2", text(second.get(0)));
        assertEquals("Ana", text(second.get(1)));
        assertTrue(second.get(2) == null);
        assertTrue(second.get(3) == null);
        assertTrue(second.get(4) == null);
    }

    @Test
    void testCommaAndMultibyteInsideQuotes() throws Exception {
        HttpTunnelResult result = parse("'a'\n'x,y ñ'\n", 0);
        assertEquals(1, result.getRows().size());
        assertEquals("x,y ñ", text(result.getRows().get(0).get(0)));
    }

    @Test
    void testMaxRows() throws Exception {
        String output = "'a'\n1\n2\n3\n";
        assertEquals(1, parse(output, 1).getRows().size());
        assertEquals(3, parse(output, 0).getRows().size());
    }

    @Test
    void testTruncatedOutputFails() {
        SQLException exception = assertThrows(SQLException.class, () -> parse("'a'\n'abc", 0));
        assertTrue(exception.getMessage().contains("unexpected sqlite3 output"));
    }

    @Test
    void testColumnTypesFromValues() throws Exception {
        assertEquals(List.of("varchar"), parse("'a'\n1\n'x'\n", 0).getColumnTypes());
        assertEquals(List.of("double"), parse("'a'\n1\n2.5\n", 0).getColumnTypes());
        assertEquals(List.of("bigint"), parse("'a'\n-3\n", 0).getColumnTypes());
    }

    @Test
    void testColumnNameWithComma() throws Exception {
        HttpTunnelResult result = parse("'a,b'\n1\n", 0);
        assertEquals(List.of("a,b"), result.getColumnNames());
        assertEquals(1, result.getRows().size());
    }

    @Test
    void testUnknownValueFails() {
        SQLException exception = assertThrows(SQLException.class, () -> parse("'a'\nfoo\n", 0));
        assertTrue(exception.getMessage().contains("unexpected sqlite3 output"));
    }
}
