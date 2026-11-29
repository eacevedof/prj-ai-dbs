package modules.connections.infrastructure.controllers;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TreeItem;
import javafx.stage.Stage;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.controllers.AbstractFxController;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.cloneconnection.CloneConnectionDto;
import modules.connections.application.deleteconnection.DeleteConnectionDto;
import modules.connections.application.listconnections.ListConnectionsDto;
import modules.connections.application.renameconnection.RenameConnectionDto;
import modules.connections.application.cloneconnection.CloneConnectionService;
import modules.connections.application.deleteconnection.DeleteConnectionService;
import modules.connections.application.listconnections.ListConnectionsService;
import modules.connections.application.renameconnection.RenameConnectionService;

/**
 * Lo que cambia las conexiones guardadas desde el panel (ConnectionsPanelController): leerlas, el dialogo de nueva o
 * editar, clonar, renombrar y borrar (siempre con confirmacion y con la conexion cerrada).
 */
final class ConnectionsPanelActions extends AbstractFxController {

    private static final String PATH_CONNECTION_DIALOG = "/modules/connections/infrastructure/views/connection-dialog.fxml";

    private final ConnectionsPanelController panel;

    ConnectionsPanelActions(ConnectionsPanelController panel) {
        this.panel = panel;
    }

    void cloneConnection() {
        Map<String, Object> connection = panel.getSelectedConnection();
        if (connection == null) return;
        try {
            Map<String, Object> clonedConnection = CloneConnectionService.getInstance().invoke(
                CloneConnectionDto.fromPrimitives(Primitives.of("connectionUuid", panel.getConnectionUuid(connection)))
            ).getConnection();
            loadConnections(panel.getConnectionUuid(clonedConnection));
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * Solo con la fila de la conexion elegida y su pestaña cerrada: borrar desde un nodo de dentro seria un accidente.
     */
    void deleteConnection() {
        TreeItem<Object> selectedItem = panel.getSelectedItem();
        if (!panel.isConnectionItem(selectedItem)) return;
        Map<String, Object> connection = panel.getConnection(selectedItem);
        if (panel.openConnectionUuids.contains(panel.getConnectionUuid(connection))) return;

        String connectionName = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME));
        if (!isDeleteConfirmed(__("¿Borrar la conexión \"{0}\"?", connectionName))) return;
        try {
            DeleteConnectionService.getInstance().invoke(
                DeleteConnectionDto.fromPrimitives(Primitives.of("connectionUuid", panel.getConnectionUuid(connection)))
            );
            loadConnections(null);
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * Recarga las conexiones y deja seleccionada la indicada (la recien creada, editada o clonada). Los nodos de las
     * conexiones que siguen se reutilizan: asi una conexion abierta no pierde su arbol al editar otra.
     */
    void loadConnections(String connectionUuidToSelect) {
        List<Map<String, Object>> connections;
        try {
            connections = ListConnectionsService.getInstance().invoke(ListConnectionsDto.fromPrimitives(Primitives.of())).getConnections();
        }
        catch (RuntimeException e) {
            showError(e);
            return;
        }
        Map<String, TreeItem<Object>> oldItemsByUuid = new HashMap<>(panel.connectionItemsByUuid);
        panel.connectionItemsByUuid.clear();
        List<TreeItem<Object>> connectionItems = new ArrayList<>();
        for (Map<String, Object> connection : connections) {
            String connectionUuid = panel.getConnectionUuid(connection);
            TreeItem<Object> connectionItem = oldItemsByUuid.get(connectionUuid);
            if (connectionItem == null) connectionItem = new TreeItem<>();
            connectionItem.setValue(connection);
            panel.connectionItemsByUuid.put(connectionUuid, connectionItem);
            connectionItems.add(connectionItem);
        }
        panel.rootItem.getChildren().setAll(connectionItems);
        panel.connectionsTreeView.refresh();
        if (connectionUuidToSelect == null) return;

        TreeItem<Object> itemToSelect = panel.connectionItemsByUuid.get(connectionUuidToSelect);
        if (itemToSelect != null) panel.connectionsTreeView.getSelectionModel().select(itemToSelect);
    }

    /**
     * connectionUuid vacio = conexion nueva.
     */
    void openConnectionDialog(String connectionUuid) {
        String dialogTitle = connectionUuid.isEmpty() ? __("Nueva conexión") : __("Editar conexión");
        LoadedDialog<ConnectionDialogController> loadedDialog = loadDialog(
            ConnectionsPanelController.class, PATH_CONNECTION_DIALOG, panel.connectionsTreeView.getScene().getWindow(), dialogTitle
        );
        ConnectionDialogController connectionDialogController = loadedDialog.controller();
        Stage dialogStage = loadedDialog.stage();

        try {
            connectionDialogController.loadConnection(connectionUuid, this::loadConnections);
        }
        catch (RuntimeException e) {
            showError(e);
            return;
        }
        dialogStage.showAndWait();
    }

    /**
     * Pide el nombre nuevo (con el actual escrito) y lo guarda; la conexion sigue elegida.
     */
    void renameConnection() {
        Map<String, Object> connection = panel.getSelectedConnection();
        if (connection == null) return;
        String currentName = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME));
        TextInputDialog renameDialog = new TextInputDialog(currentName);
        ThemeComponent.getInstance().applyTo(renameDialog);
        renameDialog.setTitle(__("Renombrar la conexión"));
        renameDialog.setHeaderText(null);
        renameDialog.setContentText(__("Nombre"));
        renameDialog.initOwner(panel.connectionsTreeView.getScene().getWindow());
        String newName = renameDialog.showAndWait().map(String::trim).orElse("");
        if (newName.isEmpty() || newName.equals(currentName)) return;
        try {
            RenameConnectionService.getInstance().invoke(RenameConnectionDto.fromPrimitives(Primitives.of(
                "connectionUuid", panel.getConnectionUuid(connection), "connectionName", newName
            )));
            loadConnections(panel.getConnectionUuid(connection));
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }
}
