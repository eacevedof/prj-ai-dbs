package modules.shared.domain;

import java.util.List;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.shared.domain.services.SqlScriptSplitter;

/**
 * b3: las migraciones de la BD local se trocean por ";" sin cortar dentro de comentarios ni literales (antes un ";"
 * en un comentario -- partia la sentencia y la migracion fallaba).
 */
final class SqlScriptSplitterTest extends AbstractTestCase {

    private final SqlScriptSplitter sqlScriptSplitter = SqlScriptSplitter.getInstance();

    @Test
    void testSemicolonsInCommentsAndLiteralsDoNotSplit() {
        String sql = """
            -- tabla de prueba; con punto y coma en el comentario
            CREATE TABLE t (
                id INTEGER PRIMARY KEY, /* uno; dos */
                note TEXT DEFAULT 'a;b' -- y otro; aqui
            );
            INSERT INTO t (note) VALUES ('it''s; ok');
            -- solo un comentario al final;
            """;

        List<String> statements = sqlScriptSplitter.getStatements(sql);

        assertEquals(2, statements.size());
        assertTrue(statements.get(0).contains("DEFAULT 'a;b'"));
        assertTrue(statements.get(0).endsWith(")"));
        assertEquals("INSERT INTO t (note) VALUES ('it''s; ok')", statements.get(1));
    }

    @Test
    void testBlankScriptHasNoStatements() {
        assertEquals(0, sqlScriptSplitter.getStatements("  ;\n ; -- nada\n").size());
    }
}
