package modules.explorer.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import javafx.application.Platform;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.services.SqlDialect;
import modules.shared.infrastructure.components.menus.MenuHeaderComponent;

import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.explorer.domain.enums.ExplorerNodeTypeEnum;

/**
 * El menu contextual del arbol de objetos: el de una tabla va agrupado en bloques con una cabecera, el de una vista y
 * el de una columna siguen como estaban. Se construye la celda sin mostrar ninguna ventana.
 */
final class ExplorerTreeCellViewTest extends AbstractTestCase {

    @BeforeAll
    static void startJavaFx() {
        bootFreshDatabase("ExplorerTreeCellViewTest");
        try {
            Platform.startup(() -> { });
        }
        catch (IllegalStateException e) {
            // ya arrancado por otra clase de test
        }
    }

    @Test
    void testTableMenuIsGroupedInBlocks() throws Exception {
        ExplorerNode tableNode = ExplorerNode.of(ExplorerNodeTypeEnum.TABLE, "shop", "customers", "customers");

        List<MenuItem> mysqlItems = getMenuItems(SqlDialect.MYSQL, tableNode);
        List<MenuItem> sqliteItems = getMenuItems(SqlDialect.SQLITE, tableNode);
        List<MenuItem> pgsqlItems = getMenuItems(SqlDialect.PGSQL, tableNode);

        assertEquals(List.of(
            __("Tabla"), __("Refrescar (F5)"), "-",
            __("Ver datos (F11)"), __("SELECT en pestaña nueva"), __("Insertar nombre en el editor"), __("Copiar nombre"), "-",
            __("Info: DDL, índices y tamaño"), "SHOW CREATE TABLE", "-",
            __("Cambiar nombre... (F2)"), __("Editar tabla (columnas, índices...)"), __("Duplicar tabla"), __("Copiar tabla a otro servidor/BD..."), "-",
            __("Vaciar tabla (TRUNCATE)..."), "-",
            __("Eliminar tabla... (Supr)")
        ), getMenuTexts(mysqlItems));
        assertEquals(List.of(
            __("Tabla"), __("Refrescar (F5)"), "-",
            __("Ver datos (F11)"), __("SELECT en pestaña nueva"), __("Insertar nombre en el editor"), __("Copiar nombre"), "-",
            __("Info: DDL, índices y tamaño"), __("Ver definición"), "-",
            __("Cambiar nombre... (F2)"), __("Duplicar tabla"), __("Copiar tabla a otro servidor/BD..."), "-",
            __("Vaciar tabla (TRUNCATE)..."), "-",
            __("Eliminar tabla... (Supr)")
        ), getMenuTexts(sqliteItems));
        assertEquals(List.of(
            __("Tabla"), __("Refrescar (F5)"), "-",
            __("Ver datos (F11)"), __("SELECT en pestaña nueva"), __("Insertar nombre en el editor"), __("Copiar nombre"), "-",
            __("Info: DDL, índices y tamaño"), "-",
            __("Cambiar nombre... (F2)"), __("Duplicar tabla"), __("Copiar tabla a otro servidor/BD..."), "-",
            __("Vaciar tabla (TRUNCATE)..."), "-",
            __("Eliminar tabla... (Supr)")
        ), getMenuTexts(pgsqlItems));

        for (List<MenuItem> menuItems : List.of(mysqlItems, sqliteItems, pgsqlItems)) {
            List<String> menuTexts = getMenuTexts(menuItems);
            assertFalse("-".equals(menuTexts.get(0)));
            assertFalse("-".equals(menuTexts.get(menuTexts.size() - 1)));
            assertEquals(__("Refrescar (F5)"), menuTexts.get(1));
            for (int i = 1; i < menuTexts.size(); i++) {
                assertFalse("-".equals(menuTexts.get(i)) && "-".equals(menuTexts.get(i - 1)));
            }

            MenuItem headerItem = menuItems.get(0);
            assertTrue(headerItem.isDisable());
            assertTrue(headerItem.getOnAction() == null);
            assertTrue(headerItem.getGraphic() == null);
            assertTrue(headerItem.getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
            for (int i = 1; i < menuItems.size(); i++) {
                assertFalse(menuItems.get(i).getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
            }
        }
    }

    @Test
    void testViewAndColumnMenusAreUnchanged() throws Exception {
        ExplorerNode viewNode = ExplorerNode.of(ExplorerNodeTypeEnum.VIEW, "main", "v_customers", "v_customers");
        ExplorerNode columnNode = ExplorerNode.ofColumn("shop", "id", "id", true);

        List<MenuItem> viewItems = getMenuItems(SqlDialect.SQLITE, viewNode);
        List<MenuItem> columnItems = getMenuItems(SqlDialect.MYSQL, columnNode);

        assertEquals(List.of(
            __("Ver datos (F11)"), __("SELECT en pestaña nueva"), __("Info: DDL, índices y tamaño"), __("Insertar nombre en el editor"),
            __("Ver definición"), __("Copiar nombre"), "-", __("Refrescar (F5)")
        ), getMenuTexts(viewItems));
        assertEquals(List.of(
            __("Insertar nombre en el editor"), __("Cambiar nombre... (F2)"), __("Copiar nombre"), "-", __("Refrescar (F5)")
        ), getMenuTexts(columnItems));
        for (MenuItem menuItem : viewItems) {
            assertFalse(menuItem.getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
        }
        for (MenuItem menuItem : columnItems) {
            assertFalse(menuItem.getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
        }
    }

    private List<MenuItem> getMenuItems(String dbEngine, ExplorerNode explorerNode) throws Exception {
        CompletableFuture<List<MenuItem>> menuItemsFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ExplorerTreeController tree = ExplorerTreeController.getInstance();
                tree.dbEngine = dbEngine;
                TreeCell<Object> treeCell = new TreeCell<>();
                tree.updateCell(treeCell, new TreeItem<>(explorerNode));
                menuItemsFuture.complete(List.copyOf(treeCell.getContextMenu().getItems()));
            }
            catch (Exception e) {
                menuItemsFuture.completeExceptionally(e);
            }
        });
        return menuItemsFuture.get(20, TimeUnit.SECONDS);
    }

    private List<String> getMenuTexts(List<MenuItem> menuItems) {
        List<String> menuTexts = new ArrayList<>();
        for (MenuItem menuItem : menuItems) {
            menuTexts.add(menuItem instanceof SeparatorMenuItem ? "-" : menuItem.getText());
        }
        return menuTexts;
    }
}
