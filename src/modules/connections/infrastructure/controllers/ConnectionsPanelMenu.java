package modules.connections.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TreeItem;

import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.components.files.FolderOpenerComponent;
import modules.shared.infrastructure.components.icons.AppIcon;
import modules.shared.infrastructure.components.menus.MenuHeaderComponent;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;

/**
 * El menu contextual de cada conexion del panel (ConnectionsPanelController): lo mismo que la barra (abrir, editar,
 * clonar, borrar) mas renombrar y, si es un fichero local, abrir su carpeta.
 */
final class ConnectionsPanelMenu {

    private final ConnectionsPanelController panel;

    ConnectionsPanelMenu(ConnectionsPanelController panel) {
        this.panel = panel;
    }

    /**
     * Clic derecho en una conexion: lo mismo que la barra (abrir, editar, clonar, borrar) mas renombrar. Cada opcion
     * elige antes la conexion del menu. Borrar pide confirmacion siempre y solo con la conexion cerrada.
     */
    ContextMenu getConnectionContextMenu(TreeItem<Object> connectionItem, boolean isOpen) {
        MenuItem openMenuItem = getMenuItem(AppIconEnum.CONNECT, __("Conectar"), connectionItem, panel::onOpenConnection);
        openMenuItem.setDisable(isOpen);
        MenuItem editMenuItem = getMenuItem(AppIconEnum.EDIT, __("Editar..."), connectionItem, panel::onEditConnection);
        MenuItem cloneMenuItem = getMenuItem(AppIconEnum.COPY, __("Clonar"), connectionItem, panel.panelActions::cloneConnection);
        MenuItem renameMenuItem = getMenuItem(AppIconEnum.TEXT, __("Renombrar..."), connectionItem, panel.panelActions::renameConnection);
        MenuItem disconnectMenuItem = getMenuItem(AppIconEnum.DISCONNECT, __("Desconectar"), connectionItem, panel::onDisconnectConnection);
        disconnectMenuItem.setDisable(!isOpen);
        MenuItem deleteMenuItem = getMenuItem(AppIconEnum.DELETE, isOpen ? __("Eliminar (desconéctala antes)") : __("Eliminar"), connectionItem, panel.panelActions::deleteConnection);
        deleteMenuItem.setDisable(isOpen);
        MenuItem refreshMenuItem = getMenuItem(AppIconEnum.REFRESH, __("Refrescar (F5)"), connectionItem, panel::onRefresh);
        ConnectionTreeHandler treeHandler = panel.getTreeHandler(connectionItem);
        refreshMenuItem.setDisable(treeHandler == null);
        MenuItem createDatabaseMenuItem = getMenuItem(AppIconEnum.DATABASE_NEW, __("Crear BD..."), connectionItem, panel::onCreateDatabase);
        createDatabaseMenuItem.setDisable(treeHandler == null || !treeHandler.canCreateDatabase());
        List<MenuItem> menuItems = new ArrayList<>(List.of(
            MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Conexión")),
            openMenuItem, disconnectMenuItem, refreshMenuItem, new SeparatorMenuItem(),
            cloneMenuItem, renameMenuItem, editMenuItem, new SeparatorMenuItem(),
            deleteMenuItem, new SeparatorMenuItem()
        ));
        String localPath = getLocalPath(panel.getConnection(connectionItem));
        if (!localPath.isEmpty()) {
            MenuItem openFolderMenuItem = getMenuItem(AppIconEnum.FOLDER, __("Abrir carpeta contenedora"), connectionItem, () -> panel.openContainingFolder(localPath));
            openFolderMenuItem.setDisable(FolderOpenerComponent.getInstance().getExistingFolder(localPath) == null);
            menuItems.add(openFolderMenuItem);
            menuItems.add(new SeparatorMenuItem());
        }
        menuItems.add(MenuHeaderComponent.getInstance().getMenuHeaderItem(__("Bases de datos")));
        menuItems.add(createDatabaseMenuItem);
        ContextMenu contextMenu = new ContextMenu();
        contextMenu.getItems().setAll(menuItems);
        return contextMenu;
    }

    /**
     * La ruta local de la conexion (el .sqlite de SQLite local o la carpeta de Ficheros); vacio si no tiene (servidores,
     * SQLite por el tunel PHP, cuya ruta es del servidor remoto).
     */
    private String getLocalPath(Map<String, Object> connection) {
        String dbEngine = getTrimmedString(connection.get(ConnectionsKeyEnum.DB_ENGINE));
        boolean isLocalSqlite = DbEngineEnum.SQLITE.equals(dbEngine) && !getBool(connection.get(ConnectionsKeyEnum.HTTP_ENABLED));
        if (!isLocalSqlite && !DbEngineEnum.FILES.equals(dbEngine)) return "";
        return getTrimmedString(connection.get(ConnectionsKeyEnum.DATABASE_NAME));
    }

    private MenuItem getMenuItem(String iconName, String text, TreeItem<Object> connectionItem, Runnable action) {
        MenuItem menuItem = new MenuItem(text, AppIcon.of(iconName));
        menuItem.setMnemonicParsing(false);
        menuItem.setOnAction(actionEvent -> {
            panel.selectOnly(connectionItem);
            action.run();
        });
        return menuItem;
    }
}
