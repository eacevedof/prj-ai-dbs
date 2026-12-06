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

    @Test
    void testDatabaseMenuIsGroupedInBlocks() throws Exception {
        ExplorerNode databaseNode = ExplorerNode.of(ExplorerNodeTypeEnum.DATABASE, "shop", "shop", "shop");
        ExplorerNode systemDatabaseNode = ExplorerNode.of(ExplorerNodeTypeEnum.DATABASE, "mysql", "mysql", "mysql");

        List<MenuItem> mysqlItems = getMenuItems(SqlDialect.MYSQL, databaseNode);
        List<MenuItem> pgsqlItems = getMenuItems(SqlDialect.PGSQL, databaseNode);
        List<MenuItem> sqliteItems = getMenuItems(SqlDialect.SQLITE, databaseNode);
        List<MenuItem> filesItems = getFilesMenuItems(databaseNode);
        List<MenuItem> systemItems = getMenuItems(SqlDialect.MYSQL, systemDatabaseNode);

        String refresh = __("Refrescar (F5)");
        String useDatabase = __("Usar esta BD");
        String copyName = __("Copiar nombre");
        String copyDatabase = __("Copiar BD a otro servidor/BD...");
        String executeFile = __("Ejecutar fichero SQL...");
        String emptyDatabase = __("Vaciar BD (eliminar todas sus tablas y vistas)...");
        String tables = __("Tablas");
        String createTable = __("Crear tabla...");
        String copyTables = __("Copiar tablas a otro servidor/BD...");

        List<String> mysqlTexts = List.of(
            __("Base de datos"), refresh, "-",
            useDatabase, copyName, "SHOW CREATE DATABASE", "-",
            __("Renombrar BD... (F2)"), __("Alterar BD (juego de caracteres, solo lectura...)"), __("Duplicar BD..."), copyDatabase, __("Crear BD..."), "-",
            __("Volcado SQL (exportar a .sql)..."), executeFile, "-",
            emptyDatabase, "-",
            __("Eliminar BD..."), "-",
            tables, refresh, createTable, copyTables
        );
        assertEquals(mysqlTexts, getMenuTexts(mysqlItems));
        assertEquals(List.of(
            __("Base de datos"), refresh, "-",
            useDatabase, copyName, __("Ver definición"), "-",
            __("Renombrar BD... (F2)"), __("Alterar BD (propietario, comentario...)"), __("Duplicar BD (solo tablas)..."), copyDatabase, __("Crear BD..."), "-",
            executeFile, "-",
            emptyDatabase, "-",
            __("Eliminar BD..."), "-",
            tables, refresh, createTable, copyTables
        ), getMenuTexts(pgsqlItems));
        assertEquals(List.of(
            __("Base de datos"), refresh, "-",
            useDatabase, copyName, "-",
            __("Renombrar BD (SQLite: el nombre main es fijo; el fichero se cambia en Editar conexión)"),
            __("Alterar BD (SQLite: la BD es un fichero, no tiene opciones que cambiar)"),
            __("Duplicar BD (solo tablas, a otro fichero .sqlite junto a este)..."), copyDatabase,
            __("Crear BD (SQLite: cada BD es un fichero; crea otra conexión con su ruta)"), "-",
            executeFile, "-",
            emptyDatabase, "-",
            __("Eliminar BD (SQLite: main no se puede eliminar; se borra el fichero en el disco)"), "-",
            tables, refresh, createTable, copyTables
        ), getMenuTexts(sqliteItems));
        assertEquals(List.of(
            __("Base de datos"), refresh, "-",
            useDatabase, copyName, "-",
            __("Renombrar BD (Ficheros: main es la carpeta de la conexión, su nombre es fijo)"),
            __("Alterar BD (Ficheros: la BD es la carpeta de la conexión, no tiene opciones)"),
            __("Duplicar BD (Ficheros: la BD es la carpeta; se copia en el disco)"), copyDatabase,
            __("Crear BD (Ficheros: la BD es la carpeta; una tabla nueva, con CREATE TABLE)"), "-",
            executeFile, "-",
            __("Vaciar BD (Ficheros: las tablas son los ficheros de la carpeta; se borran en el disco)"), "-",
            __("Eliminar BD (Ficheros: la BD es la carpeta; los ficheros se borran en el disco)"), "-",
            tables, refresh, createTable, copyTables
        ), getMenuTexts(filesItems));
        assertEquals(mysqlTexts, getMenuTexts(systemItems));

        assertEquals(List.of(0, 20), getDisabledIndexes(mysqlItems));
        assertEquals(List.of(0, 19), getDisabledIndexes(pgsqlItems));
        assertEquals(List.of(0, 6, 7, 10, 16, 18), getDisabledIndexes(sqliteItems));
        assertEquals(List.of(0, 6, 7, 8, 10, 14, 16, 18), getDisabledIndexes(filesItems));
        assertEquals(List.of(0, 7, 16, 18, 20), getDisabledIndexes(systemItems));

        assertEquals(List.of(0, 20), getHeaderIndexes(mysqlItems));
        assertEquals(List.of(0, 19), getHeaderIndexes(pgsqlItems));
        assertEquals(List.of(0, 18), getHeaderIndexes(sqliteItems));
        assertEquals(List.of(0, 18), getHeaderIndexes(filesItems));
        assertEquals(List.of(0, 20), getHeaderIndexes(systemItems));
        for (List<MenuItem> menuItems : List.of(mysqlItems, pgsqlItems, sqliteItems, filesItems, systemItems)) {
            for (int headerIndex : getHeaderIndexes(menuItems)) {
                assertTrue(menuItems.get(headerIndex).getOnAction() == null);
                assertTrue(menuItems.get(headerIndex).getGraphic() == null);
            }
            List<String> menuTexts = getMenuTexts(menuItems);
            assertEquals(1, menuTexts.indexOf(refresh));
            assertEquals(getHeaderIndexes(menuItems).get(1) + 1, menuTexts.lastIndexOf(refresh));
        }
    }

    @Test
    void testTablesFolderMenuIsGroupedInBlocks() throws Exception {
        ExplorerNode folderNode = ExplorerNode.ofFolder("shop", "Tablas", "Tablas (0)", ExplorerNodeTypeEnum.TABLE);

        List<MenuItem> mysqlItems = getMenuItems(SqlDialect.MYSQL, folderNode);
        String copyTables = __("Copiar tablas a otro servidor/BD...");
        MenuItem copyTablesItem = getMenuItemByText(mysqlItems, copyTables);
        assertFalse(copyTablesItem.isDisable());
        copyTablesItem.getParentPopup().getOnShowing().handle(null);
        assertTrue(copyTablesItem.isDisable());

        List<MenuItem> pgsqlItems = getMenuItems(SqlDialect.PGSQL, folderNode);
        List<MenuItem> sqliteItems = getMenuItems(SqlDialect.SQLITE, folderNode);
        List<MenuItem> filesItems = getFilesMenuItems(folderNode);

        List<String> expectedTexts = List.of(__("Tablas"), __("Refrescar (F5)"), "-", __("Crear tabla..."), copyTables);
        assertEquals(expectedTexts, getMenuTexts(mysqlItems));
        assertEquals(expectedTexts, getMenuTexts(pgsqlItems));
        assertEquals(expectedTexts, getMenuTexts(sqliteItems));
        assertEquals(expectedTexts, getMenuTexts(filesItems));

        assertEquals(List.of(0), getDisabledIndexes(pgsqlItems));
        for (List<MenuItem> menuItems : List.of(mysqlItems, pgsqlItems, sqliteItems, filesItems)) {
            assertEquals(List.of(0), getHeaderIndexes(menuItems));
            assertTrue(menuItems.get(0).getOnAction() == null);
            assertTrue(menuItems.get(0).getGraphic() == null);
        }
    }

    @Test
    void testOtherFolderMenusAreUnchanged() throws Exception {
        ExplorerNode folderNode = ExplorerNode.ofFolder("shop", "Vistas", "Vistas (0)", ExplorerNodeTypeEnum.VIEW);

        List<MenuItem> mysqlItems = getMenuItems(SqlDialect.MYSQL, folderNode);
        List<MenuItem> sqliteItems = getMenuItems(SqlDialect.SQLITE, folderNode);

        assertEquals(List.of("-", __("Refrescar (F5)")), getMenuTexts(mysqlItems));
        assertEquals(List.of("-", __("Refrescar (F5)")), getMenuTexts(sqliteItems));
        assertEquals(List.of(), getHeaderIndexes(mysqlItems));
        assertEquals(List.of(), getHeaderIndexes(sqliteItems));
    }

    @Test
    void testDatabaseMenuCopyTablesIsDisabledWithoutTables() throws Exception {
        String copyTables = __("Copiar tablas a otro servidor/BD...");
        ExplorerNode databaseNode = ExplorerNode.of(ExplorerNodeTypeEnum.DATABASE, "shop", "shop", "shop");
        ExplorerNode viewsFolderNode = ExplorerNode.ofFolder("shop", "Vistas", "Vistas", ExplorerNodeTypeEnum.VIEW);
        ExplorerNode tablesFolderNode = ExplorerNode.ofFolder("shop", "Tablas", "Tablas", ExplorerNodeTypeEnum.TABLE);
        TreeItem<Object> viewsFolderItem = getParentItem(viewsFolderNode, List.of(
            getNodeItem(ExplorerNodeTypeEnum.VIEW, "shop", "v_customers")
        ));

        List<TreeItem<Object>> databaseItems = List.of(
            getParentItem(databaseNode, List.of()),
            getParentItem(databaseNode, List.of(getNodeItem(ExplorerNodeTypeEnum.LOADING, "", ""))),
            getParentItem(databaseNode, List.of(viewsFolderItem, getParentItem(tablesFolderNode, List.of()))),
            getParentItem(databaseNode, List.of(viewsFolderItem)),
            getParentItem(databaseNode, List.of(getNodeItem(ExplorerNodeTypeEnum.ERROR, "", "boom")))
        );
        for (TreeItem<Object> databaseItem : databaseItems) {
            List<String> copyCalls = new ArrayList<>();
            List<MenuItem> menuItems = buildMenuItems(SqlDialect.MYSQL, false, databaseItem, copyCalls);
            assertTrue(getMenuTexts(menuItems).contains(copyTables));
            MenuItem copyTablesItem = getMenuItemByText(menuItems, copyTables);
            assertFalse(copyTablesItem.isDisable());
            copyTablesItem.getParentPopup().getOnShowing().handle(null);
            assertTrue(copyTablesItem.isDisable());
            copyTablesItem.fire();
            assertEquals(List.of(), copyCalls);
        }
    }

    @Test
    void testDatabaseMenuCopyTablesSendsVisibleTables() throws Exception {
        String copyTables = __("Copiar tablas a otro servidor/BD...");
        ExplorerNode databaseNode = ExplorerNode.of(ExplorerNodeTypeEnum.DATABASE, "shop", "shop", "shop");
        ExplorerNode viewsFolderNode = ExplorerNode.ofFolder("shop", "Vistas", "Vistas", ExplorerNodeTypeEnum.VIEW);
        ExplorerNode tablesFolderNode = ExplorerNode.ofFolder("shop", "Tablas", "Tablas", ExplorerNodeTypeEnum.TABLE);

        for (boolean isFilesConnection : List.of(false, true)) {
            List<String> dbEngines = isFilesConnection ? List.of(SqlDialect.SQLITE) : List.of(SqlDialect.MYSQL, SqlDialect.PGSQL, SqlDialect.SQLITE);
            for (String dbEngine : dbEngines) {
                TreeItem<Object> tablesFolderItem = getParentItem(tablesFolderNode, List.of(
                    getNodeItem(ExplorerNodeTypeEnum.TABLE, "shop", "customers"),
                    getNodeItem(ExplorerNodeTypeEnum.TABLE, "shop", "orders"),
                    getNodeItem(ExplorerNodeTypeEnum.LOADING, "", "")
                ));
                TreeItem<Object> viewsFolderItem = getParentItem(viewsFolderNode, List.of(
                    getNodeItem(ExplorerNodeTypeEnum.VIEW, "shop", "v_customers")
                ));
                TreeItem<Object> databaseItem = getParentItem(databaseNode, List.of(viewsFolderItem, tablesFolderItem));
                List<String> copyCalls = new ArrayList<>();

                List<MenuItem> menuItems = buildMenuItems(dbEngine, isFilesConnection, databaseItem, copyCalls);
                assertTrue(getMenuTexts(menuItems).contains(copyTables));
                MenuItem copyTablesItem = getMenuItemByText(menuItems, copyTables);
                copyTablesItem.getParentPopup().getOnShowing().handle(null);
                assertFalse(copyTablesItem.isDisable());
                copyTablesItem.fire();
                assertEquals(List.of("shop:customers,orders"), copyCalls);

                tablesFolderItem.getChildren().clear();
                copyTablesItem.getParentPopup().getOnShowing().handle(null);
                assertTrue(copyTablesItem.isDisable());
                copyTablesItem.fire();
                assertEquals(List.of("shop:customers,orders"), copyCalls);
            }
        }
    }

    private List<MenuItem> getMenuItems(String dbEngine, ExplorerNode explorerNode) throws Exception {
        return buildMenuItems(dbEngine, false, explorerNode);
    }

    private List<MenuItem> getFilesMenuItems(ExplorerNode explorerNode) throws Exception {
        return buildMenuItems(SqlDialect.SQLITE, true, explorerNode);
    }

    private List<MenuItem> buildMenuItems(String dbEngine, boolean isFilesConnection, ExplorerNode explorerNode) throws Exception {
        return buildMenuItems(dbEngine, isFilesConnection, new TreeItem<>(explorerNode), new ArrayList<>());
    }

    /**
     * Cada llamada crea su propio arbol (getInstance devuelve una instancia nueva) con el motor y el tipo de conexion
     * que se piden, sobre el nodo dado (con sus hijos si los tiene). Cada envio de tablas a otra BD se apunta en
     * copyCalls como "<bd>:<tabla1>,<tabla2>".
     */
    private List<MenuItem> buildMenuItems(String dbEngine, boolean isFilesConnection, TreeItem<Object> treeItem, List<String> copyCalls) throws Exception {
        CompletableFuture<List<MenuItem>> menuItemsFuture = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                ExplorerTreeController tree = ExplorerTreeController.getInstance();
                tree.dbEngine = dbEngine;
                tree.isFilesConnection = isFilesConnection;
                tree.setOnCopyToOtherDatabase((databaseName, tableNames) -> copyCalls.add(databaseName + ":" + String.join(",", tableNames)));
                TreeCell<Object> treeCell = new TreeCell<>();
                tree.updateCell(treeCell, treeItem);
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

    private List<Integer> getDisabledIndexes(List<MenuItem> menuItems) {
        List<Integer> disabledIndexes = new ArrayList<>();
        for (int i = 0; i < menuItems.size(); i++) {
            if (menuItems.get(i).isDisable()) disabledIndexes.add(i);
        }
        return disabledIndexes;
    }

    private List<Integer> getHeaderIndexes(List<MenuItem> menuItems) {
        List<Integer> headerIndexes = new ArrayList<>();
        for (int i = 0; i < menuItems.size(); i++) {
            if (menuItems.get(i).getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS)) headerIndexes.add(i);
        }
        return headerIndexes;
    }

    private MenuItem getMenuItemByText(List<MenuItem> menuItems, String text) {
        for (MenuItem menuItem : menuItems) {
            if (text.equals(menuItem.getText())) return menuItem;
        }
        throw new IllegalStateException(text);
    }

    private TreeItem<Object> getNodeItem(String type, String databaseName, String name) {
        return new TreeItem<>(ExplorerNode.of(type, databaseName, name, name));
    }

    private TreeItem<Object> getParentItem(ExplorerNode explorerNode, List<TreeItem<Object>> childItems) {
        TreeItem<Object> parentItem = new TreeItem<>(explorerNode);
        parentItem.getChildren().addAll(childItems);
        return parentItem;
    }
}
