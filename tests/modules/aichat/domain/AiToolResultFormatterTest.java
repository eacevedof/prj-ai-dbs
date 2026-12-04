package modules.aichat.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.services.AiToolResultFormatter;

/**
 * El texto que recibe el modelo por una herramienta (feature 54, fase 2): NULL, celdas largas, tope de filas y corte.
 */
final class AiToolResultFormatterTest extends AbstractTestCase {

    private static final String TRUNCATED_NOTICE = "\n… truncated, refine the query";

    private final AiToolResultFormatter formatter = AiToolResultFormatter.getInstance();

    @Test
    void testHeaderRowsAndNullAsNull() {
        String text = formatter.getTableAsText(
            List.of("id", "name"),
            List.of(Arrays.asList("1", null), List.of("2", "ana"))
        );

        assertEquals("id\tname\n1\tNULL\n2\tana\nrows: 2", text);
    }

    @Test
    void testLongCellIsCutWithAnEllipsis() {
        String longValue = "x".repeat(AiChatConfigEnum.MAX_CELL_CHARS + 100);

        String text = formatter.getTableAsText(List.of("v"), List.of(List.of(longValue)));

        String cell = text.split("\n")[1];
        assertEquals(AiChatConfigEnum.MAX_CELL_CHARS + 1, cell.length());
        assertTrue(cell.endsWith("…"));
    }

    @Test
    void testLineBreaksInACellAreShownEscaped() {
        String text = formatter.getTableAsText(List.of("v"), List.of(List.of("linea 1\nlinea 2")));

        assertTrue(text.contains("linea 1\\nlinea 2"));
        assertEquals(3, text.split("\n").length);
    }

    @Test
    void testRowCapIsSaidAtTheEnd() {
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("1"));
        rows.add(List.of("2"));

        String text = formatter.getCappedTableAsText(List.of("n"), rows, 2);

        assertTrue(text.endsWith("rows: 2 (capped at 2)"));
    }

    @Test
    void testTheWholeTextIsCutAtTheCharLimit() {
        List<List<String>> rows = new ArrayList<>();
        for (int i = 0; i < 300; i++) {
            rows.add(List.of("x".repeat(100)));
        }

        String text = formatter.getTableAsText(List.of("v"), rows);

        assertEquals(AiChatConfigEnum.MAX_TOOL_RESULT_CHARS + TRUNCATED_NOTICE.length(), text.length());
        assertTrue(text.endsWith(TRUNCATED_NOTICE));
    }
}
