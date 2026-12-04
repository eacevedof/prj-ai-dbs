package modules.shared.infrastructure.components.menus;

import javafx.scene.control.MenuItem;

/**
 * Crea la cabecera de un bloque de un menu: un MenuItem apagado y sin accion que se lee como titulo de seccion (el CSS
 * `menu-header` anula la opacidad de los items apagados y pone el texto en negrita).
 */
public final class MenuHeaderComponent {

    public static final String STYLE_CLASS = "menu-header";

    private MenuHeaderComponent() {
    }

    public static MenuHeaderComponent getInstance() {
        return new MenuHeaderComponent();
    }

    /**
     * Item cabecera con el texto ya traducido: sin icono, sin accion, apagado y sin mnemonico.
     */
    public MenuItem getMenuHeaderItem(String text) {
        MenuItem menuHeaderItem = new MenuItem(text);
        menuHeaderItem.setDisable(true);
        menuHeaderItem.setMnemonicParsing(false);
        menuHeaderItem.getStyleClass().add(STYLE_CLASS);
        return menuHeaderItem;
    }
}
