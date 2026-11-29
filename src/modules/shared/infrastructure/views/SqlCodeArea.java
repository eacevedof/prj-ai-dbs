package modules.shared.infrastructure.views;

import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.Region;

import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;

import modules.shared.infrastructure.components.fonts.FontsComponent;

/**
 * Un CodeArea de RichTextFX con el resaltado SQL de SqlHighlighter: el editor de queries (editable, con numeros de
 * linea) y los visores de solo lectura que ensenan SQL (pestaña SQL del editor de tablas, crear/alterar BD,
 * historial). Los colores salen de la clase sql-editor (styles.css y dark.css).
 * <p>
 * Pegar va siempre como texto plano: el paste() de RichTextFX 0.11 lee su propio formato del portapapeles como byte[]
 * y con JavaFX 25 llega un ByteBuffer (ClassCastException): tras copiar dentro del editor, Ctrl+V no hacia nada.
 */
public final class SqlCodeArea extends CodeArea {

    private static final String STYLE_SQL_EDITOR = "sql-editor";
    private static final String STYLE_SQL_VIEWER = "sql-viewer";

    private SqlCodeArea() {
        getStyleClass().add(STYLE_SQL_EDITOR);
        setStyle(FontsComponent.SQL_EDITOR_FONT_STYLE);
        textProperty().addListener((observable, oldText, newText) -> {
            setStyleSpans(0, SqlHighlighter.getInstance().getStyleSpans(newText));
        });
    }

    /**
     * El editor de queries: editable y con numeros de linea.
     */
    public static SqlCodeArea getEditorInstance() {
        SqlCodeArea sqlCodeArea = new SqlCodeArea();
        sqlCodeArea.setParagraphGraphicFactory(LineNumberFactory.get(sqlCodeArea));
        return sqlCodeArea;
    }

    /**
     * Un visor de solo lectura (se puede seleccionar y copiar), con las lineas largas partidas.
     */
    public static SqlCodeArea getViewerInstance() {
        SqlCodeArea sqlCodeArea = new SqlCodeArea();
        sqlCodeArea.getStyleClass().add(STYLE_SQL_VIEWER);
        sqlCodeArea.setEditable(false);
        sqlCodeArea.setWrapText(true);
        return sqlCodeArea;
    }

    /**
     * Con barras de desplazamiento: lo que se mete en la vista (un CodeArea no se desplaza solo).
     */
    public Region getScrollPane() {
        return new VirtualizedScrollPane<>(this);
    }

    /**
     * Sustituye el texto (visores): arriba del todo y sin nada que deshacer.
     */
    public void setSql(String sql) {
        replaceText(sql == null ? "" : sql);
        moveTo(0);
        requestFollowCaret();
        getUndoManager().forgetHistory();
    }

    @Override
    public void paste() {
        if (!isEditable()) return;
        Clipboard clipboard = Clipboard.getSystemClipboard();
        if (!clipboard.hasString()) return;
        String text = clipboard.getString();
        if (text == null || text.isEmpty()) return;
        replaceSelection(text.replace("\r\n", "\n").replace('\r', '\n'));
        requestFollowCaret();
    }

    /**
     * La seleccion al portapapeles como texto plano (copiar al seleccionar con el raton). false si no habia nada.
     */
    public boolean copySelectionAsPlainText() {
        String selectedText = getSelectedText();
        if (selectedText.isEmpty()) return false;
        ClipboardContent clipboardContent = new ClipboardContent();
        clipboardContent.putString(selectedText);
        Clipboard.getSystemClipboard().setContent(clipboardContent);
        return true;
    }
}
