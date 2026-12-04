package modules.shared.infrastructure;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import javafx.scene.control.MenuItem;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.shared.infrastructure.components.menus.MenuHeaderComponent;
import modules.shared.infrastructure.components.theme.ThemeComponent;

/**
 * La cabecera de un bloque de menu es un titulo: apagado, sin accion ni icono, con su clase CSS en los dos temas.
 */
final class MenuHeaderComponentTest extends AbstractTestCase {

    @Test
    void testMenuHeaderItemIsADisabledTitleWithoutAction() throws IOException {
        MenuItem menuHeaderItem = MenuHeaderComponent.getInstance().getMenuHeaderItem("Conexion");

        assertEquals("Conexion", menuHeaderItem.getText());
        assertTrue(menuHeaderItem.getGraphic() == null);
        assertTrue(menuHeaderItem.getOnAction() == null);
        assertTrue(menuHeaderItem.isDisable());
        assertFalse(menuHeaderItem.isMnemonicParsing());
        assertTrue(menuHeaderItem.getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
        assertTrue(readResource(ThemeComponent.PATH_STYLES).contains(".menu-header"));
        assertTrue(readResource(ThemeComponent.PATH_DARK_STYLES).contains(".menu-header"));
    }

    private String readResource(String path) throws IOException {
        try (InputStream inputStream = MenuHeaderComponentTest.class.getResourceAsStream(path)) {
            assertTrue(inputStream != null);
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
