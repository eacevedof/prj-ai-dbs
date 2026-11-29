package modules.workspace.infrastructure.controllers;

import java.util.List;

import javafx.event.Event;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

import static core.config.Global.__;

import modules.connections.infrastructure.controllers.ConnectionsPanelController;

/**
 * El clic derecho en la pestaña de una conexion (la de arriba, con su color): dos submenus, "Pestaña" (cerrar esta, las
 * demas, las de la derecha, todas) y "Conexion" (las opciones de su fila en el panel: editar, clonar, renombrar,
 * refrescar, crear BD, desconectar...). El de conexion se monta al abrir el menu, con el estado de ese momento.
 */
final class ConnectionTabContextMenu {

    private final TabPane connectionTabPane;
    private final ConnectionsPanelController connectionsPanelController;

    ConnectionTabContextMenu(TabPane connectionTabPane, ConnectionsPanelController connectionsPanelController) {
        this.connectionTabPane = connectionTabPane;
        this.connectionsPanelController = connectionsPanelController;
    }

    void install(Tab connectionTab, String connectionUuid) {
        Menu tabMenu = new Menu(__("Pestaña"));
        tabMenu.setMnemonicParsing(false);
        MenuItem closeMenuItem = getMenuItem(__("Cerrar (Ctrl+W)"), () -> closeTabs(List.of(connectionTab)));
        MenuItem closeOthersMenuItem = getMenuItem(__("Cerrar las demás"), () -> closeTabs(connectionTabPane.getTabs().stream().filter(otherTab -> otherTab != connectionTab).toList()));
        MenuItem closeRightMenuItem = getMenuItem(__("Cerrar las de la derecha"), () -> {
            List<Tab> tabs = connectionTabPane.getTabs();
            closeTabs(List.copyOf(tabs.subList(tabs.indexOf(connectionTab) + 1, tabs.size())));
        });
        MenuItem closeAllMenuItem = getMenuItem(__("Cerrar todas"), () -> closeTabs(List.copyOf(connectionTabPane.getTabs())));
        tabMenu.getItems().addAll(closeMenuItem, closeOthersMenuItem, closeRightMenuItem, closeAllMenuItem);

        Menu connectionMenu = new Menu(__("Conexión"));
        connectionMenu.setMnemonicParsing(false);
        ContextMenu contextMenu = new ContextMenu(tabMenu, connectionMenu);
        contextMenu.setOnShowing(windowEvent -> {
            List<Tab> tabs = connectionTabPane.getTabs();
            closeOthersMenuItem.setDisable(tabs.size() < 2);
            closeRightMenuItem.setDisable(tabs.indexOf(connectionTab) == tabs.size() - 1);
            connectionMenu.getItems().setAll(connectionsPanelController.getConnectionMenuItems(connectionUuid));
        });
        connectionTab.setContextMenu(contextMenu);
    }

    /**
     * Cierra como la X de cada una: quitar la pestaña desde codigo no lanza onClosed, que es lo que cierra las sesiones y
     * quita el arbol del panel.
     */
    private void closeTabs(List<Tab> tabs) {
        for (Tab tab : tabs) {
            Event closeRequest = new Event(Tab.TAB_CLOSE_REQUEST_EVENT);
            if (tab.getOnCloseRequest() != null) tab.getOnCloseRequest().handle(closeRequest);
            if (closeRequest.isConsumed()) continue;
            connectionTabPane.getTabs().remove(tab);
            if (tab.getOnClosed() != null) tab.getOnClosed().handle(new Event(Tab.CLOSED_EVENT));
        }
    }

    private MenuItem getMenuItem(String text, Runnable action) {
        MenuItem menuItem = new MenuItem(text);
        menuItem.setMnemonicParsing(false);
        menuItem.setOnAction(actionEvent -> action.run());
        return menuItem;
    }
}
