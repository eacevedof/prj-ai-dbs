package modules.workspace.infrastructure.controllers;

import java.util.List;

import javafx.event.Event;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;

import static core.config.Global.__;

import modules.query.infrastructure.controllers.QueryTabController;
import modules.query.infrastructure.controllers.TableDataTabController;

/**
 * El menu de cada pestaña de la conexion (query o datos), como el de los IDE: cerrar esta, las demas, todas, las no
 * modificadas y las de la derecha; las de query, ademas, Renombrar.
 */
final class ConnectionTabMenus {

    private final ConnectionTabController connectionTab;

    ConnectionTabMenus(ConnectionTabController connectionTab) {
        this.connectionTab = connectionTab;
    }

    /**
     * El de las pestañas de query: el comun mas Renombrar.
     */
    ContextMenu getQueryTabContextMenu(Tab tab, Runnable onRename) {
        ContextMenu contextMenu = getTabContextMenu(tab);
        MenuItem renameMenuItem = new MenuItem(__("Renombrar... (doble clic)"));
        renameMenuItem.setOnAction(actionEvent -> onRename.run());
        contextMenu.getItems().addAll(new SeparatorMenuItem(), renameMenuItem);
        return contextMenu;
    }

    /**
     * El menu de cada pestaña (query o datos), como el de los IDE: cerrar esta, las demas, todas, las no modificadas y
     * las de la derecha.
     */
    ContextMenu getTabContextMenu(Tab tab) {
        MenuItem closeMenuItem = new MenuItem(__("Cerrar (Ctrl+W)"));
        closeMenuItem.setOnAction(actionEvent -> closeTabs(List.of(tab)));
        MenuItem closeOthersMenuItem = new MenuItem(__("Cerrar las demás"));
        closeOthersMenuItem.setOnAction(actionEvent -> closeTabs(connectionTab.queryTabPane.getTabs().stream().filter(otherTab -> otherTab != tab).toList()));
        MenuItem closeAllMenuItem = new MenuItem(__("Cerrar todas"));
        closeAllMenuItem.setOnAction(actionEvent -> closeTabs(List.copyOf(connectionTab.queryTabPane.getTabs())));
        MenuItem closeUnmodifiedMenuItem = new MenuItem(__("Cerrar las no modificadas"));
        closeUnmodifiedMenuItem.setOnAction(actionEvent -> closeTabs(connectionTab.queryTabPane.getTabs().stream().filter(otherTab -> !isTabModified(otherTab)).toList()));
        MenuItem closeRightMenuItem = new MenuItem(__("Cerrar las de la derecha"));
        closeRightMenuItem.setOnAction(actionEvent -> {
            List<Tab> tabs = connectionTab.queryTabPane.getTabs();
            closeTabs(List.copyOf(tabs.subList(tabs.indexOf(tab) + 1, tabs.size())));
        });
        ContextMenu contextMenu = new ContextMenu(closeMenuItem, closeOthersMenuItem, closeAllMenuItem, closeUnmodifiedMenuItem, closeRightMenuItem);
        contextMenu.setOnShowing(windowEvent -> {
            List<Tab> tabs = connectionTab.queryTabPane.getTabs();
            closeOthersMenuItem.setDisable(tabs.size() < 2);
            closeRightMenuItem.setDisable(tabs.indexOf(tab) == tabs.size() - 1);
            closeUnmodifiedMenuItem.setDisable(tabs.stream().allMatch(this::isTabModified));
        });
        return contextMenu;
    }

    /**
     * Query: su SQL ya no es el de cuando se abrio. Datos: tiene cambios sin guardar.
     */
    private boolean isTabModified(Tab tab) {
        if (tab.getUserData() instanceof QueryTabController queryTabController) return queryTabController.isModified() || queryTabController.hasPendingChanges();
        if (tab.getUserData() instanceof TableDataTabController tableDataTabController) return tableDataTabController.hasPendingChanges();
        return false;
    }

    /**
     * Cierra como la X de cada una: pasa por su aviso de cerrar (los cambios sin guardar de una de datos) y por su
     * limpieza (quitar una pestaña desde codigo no lanza ninguno de los dos). Si se cierran todas las de query, queda
     * una vacia.
     */
    void closeTabs(List<Tab> tabs) {
        for (Tab tab : tabs) {
            Event closeRequest = new Event(Tab.TAB_CLOSE_REQUEST_EVENT);
            if (tab.getOnCloseRequest() != null) tab.getOnCloseRequest().handle(closeRequest);
            if (closeRequest.isConsumed()) continue;
            connectionTab.queryTabPane.getTabs().remove(tab);
            if (tab.getOnClosed() != null) tab.getOnClosed().handle(new Event(Tab.CLOSED_EVENT));
        }
    }
}
