package modules.shared.infrastructure.components.fonts;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

import javafx.scene.text.Font;

/**
 * Las fuentes que lleva la app dentro (no dependen de las del sistema): JetBrains Mono para el SQL (editor,
 * autocompletado y resultado en texto). Se registran una vez al arrancar (DesktopApplication, que anota en errors.log
 * la que no cargue); desde ahi el CSS las usa por su familia, FAMILY_JETBRAINS_MONO. Licencia SIL OFL 1.1
 * (fonts/OFL.txt).
 */
public final class FontsComponent {

    public static final String FAMILY_JETBRAINS_MONO = "JetBrains Mono";
    // en linea en el editor SQL (RichTextFX): su code-area.css va en el propio nodo y ganaria a styles.css
    public static final String SQL_EDITOR_FONT_STYLE = "-fx-font-family: \"" + FAMILY_JETBRAINS_MONO + "\", \"Consolas\", \"DejaVu Sans Mono\", \"Menlo\", monospace;";
    public static final List<String> FONT_FILES = List.of(
        "JetBrainsMono-Regular.ttf", "JetBrainsMono-Bold.ttf", "JetBrainsMono-Italic.ttf"
    );
    private static final String PATH_FONTS = "/modules/shared/infrastructure/fonts/";
    private static final double LOAD_SIZE = 13;

    private FontsComponent() {
    }

    public static FontsComponent getInstance() {
        return new FontsComponent();
    }

    /**
     * Registra una de FONT_FILES. Si no se puede, el CSS cae a la siguiente de la lista (Consolas...): no impide
     * arrancar.
     * @throws IOException si no esta en la app (FileNotFoundException) o no se puede leer como fuente
     */
    public void load(String fontFile) throws IOException {
        try (InputStream fontStream = FontsComponent.class.getResourceAsStream(PATH_FONTS + fontFile)) {
            if (fontStream == null) throw new FileNotFoundException(PATH_FONTS + fontFile);
            if (Font.loadFont(fontStream, LOAD_SIZE) == null) throw new IOException("not a font: " + PATH_FONTS + fontFile);
        }
    }
}
