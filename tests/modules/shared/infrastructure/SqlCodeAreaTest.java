package modules.shared.infrastructure;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.shared.infrastructure.views.SqlCodeArea;

/**
 * El editor SQL (punto 12 del to-do): Ctrl+V tras copiar dentro del propio editor (el paste() de RichTextFX 0.11 daba
 * ClassCastException con JavaFX 25 y no pegaba), copiar al seleccionar en texto plano y los visores de solo lectura.
 * Usa el portapapeles del sistema: lo deja como estaba.
 */
final class SqlCodeAreaTest extends AbstractTestCase {

    private static final String CLIPBOARD_PROBE = "aidbs-clipboard-probe";
    private static final String CLIPBOARD_UNAVAILABLE = "clipboard-unavailable";

    @BeforeAll
    static void startJavaFx() {
        try {
            Platform.startup(() -> { });
        }
        catch (IllegalStateException e) {
            // ya arrancado por otra clase de test
        }
    }

    @Test
    void testPasteAfterCopyInsideTheEditorAndCopySelectionAsPlainText() throws Exception {
        String result = runOnFxThread(() -> {
            Clipboard clipboard = Clipboard.getSystemClipboard();
            String previousText = clipboard.hasString() ? clipboard.getString() : null;
            try {
                ClipboardContent probe = new ClipboardContent();
                probe.putString(CLIPBOARD_PROBE);
                clipboard.setContent(probe);
                if (!CLIPBOARD_PROBE.equals(clipboard.getString())) return CLIPBOARD_UNAVAILABLE;

                SqlCodeArea sqlCodeArea = SqlCodeArea.getEditorInstance();
                sqlCodeArea.replaceText("SELECT 1;");
                sqlCodeArea.selectAll();
                sqlCodeArea.copy();
                sqlCodeArea.moveTo(sqlCodeArea.getLength());
                sqlCodeArea.paste();

                sqlCodeArea.selectRange(0, 6);
                boolean isCopied = sqlCodeArea.copySelectionAsPlainText();
                sqlCodeArea.deselect();
                boolean isEmptyCopied = sqlCodeArea.copySelectionAsPlainText();
                return sqlCodeArea.getText() + "|" + isCopied + "|" + clipboard.getString() + "|" + isEmptyCopied;
            }
            finally {
                ClipboardContent restored = new ClipboardContent();
                if (previousText != null) restored.putString(previousText);
                clipboard.setContent(restored);
            }
        });

        Assumptions.assumeFalse(CLIPBOARD_UNAVAILABLE.equals(result), "system clipboard not available: paste test skipped");
        assertEquals("SELECT 1;SELECT 1;|true|SELECT|false", result);
    }

    @Test
    void testViewerIsReadOnlyAndHighlights() throws Exception {
        String result = runOnFxThread(() -> {
            SqlCodeArea sqlViewer = SqlCodeArea.getViewerInstance();
            sqlViewer.setSql("-- comentario\nSELECT 1;");
            sqlViewer.paste();
            return sqlViewer.isEditable() + "|" + sqlViewer.getText() + "|" + sqlViewer.getStyleOfChar(0) + "|"
                + sqlViewer.getStyleClass().contains("sql-viewer");
        });

        assertEquals("false|-- comentario\nSELECT 1;|[sql-comment]|true", result);
    }

    private interface FxWork {
        String run() throws Exception;
    }

    private String runOnFxThread(FxWork fxWork) throws Exception {
        CompletableFuture<String> result = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                result.complete(fxWork.run());
            }
            catch (Exception | Error e) {
                result.completeExceptionally(e);
            }
        });
        return result.get(20, TimeUnit.SECONDS);
    }
}
