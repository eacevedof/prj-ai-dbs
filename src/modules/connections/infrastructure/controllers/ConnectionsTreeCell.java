package modules.connections.infrastructure.controllers;

import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.control.TreeCell;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.Dragboard;
import javafx.scene.input.TransferMode;
import javafx.scene.layout.HBox;

import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.components.icons.AppIcon;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.infrastructure.views.EngineIcon;

/**
 * Una conexion: enchufe con su color, nombre, motor si no es MySQL, PROD y user@host en el tooltip. Lo de
 * debajo (BD, tablas...) lo pinta el arbol de esa conexion.
 */
final class ConnectionsTreeCell extends TreeCell<Object> {

    private final ConnectionsPanelController panel;

    // arrastrar una BD, tabla, vista o columna al editor suelta su nombre, como el doble clic
    ConnectionsTreeCell(ConnectionsPanelController panel) {
        this.panel = panel;
        setOnDragDetected(mouseEvent -> {
            if (isEmpty() || getTreeItem() == null) return;
            ConnectionTreeHandler treeHandler = panel.getTreeHandler(getTreeItem());
            String dragText = treeHandler == null ? "" : treeHandler.getDragText(getTreeItem());
            if (dragText.isEmpty()) return;
            Dragboard dragboard = startDragAndDrop(TransferMode.COPY);
            ClipboardContent clipboardContent = new ClipboardContent();
            clipboardContent.putString(dragText);
            dragboard.setContent(clipboardContent);
            mouseEvent.consume();
        });
    }

    @Override
    protected void updateItem(Object value, boolean isEmpty) {
        super.updateItem(value, isEmpty);
        getStyleClass().removeIf(styleClass -> styleClass.startsWith("explorer-"));
        setContextMenu(null);
        setTooltip(null);
        if (isEmpty || value == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        if (!(value instanceof Map<?, ?>)) {
            ConnectionTreeHandler treeHandler = panel.getTreeHandler(getTreeItem());
            setText(null);
            setGraphic(null);
            if (treeHandler != null) treeHandler.updateCell(this, getTreeItem());
            return;
        }
        Map<String, Object> connection = panel.getConnection(getTreeItem());
        // un enchufe del color de su entorno (prod rojo, pre naranja...), como el "Connect" de SQLyog
        AppIcon plugIcon = AppIcon.ofPlug(getTrimmedString(connection.get(ConnectionsKeyEnum.COLOR_HEX)));

        Label nameLabel = new Label(getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME)));
        nameLabel.setMnemonicParsing(false);
        boolean isOpen = panel.openConnectionUuids.contains(panel.getConnectionUuid(connection));
        nameLabel.getStyleClass().add(isOpen ? "connection-open" : "connection-closed");
        // sin conexion: el enchufe apagado y el estado escrito; conectada: el enchufe en color y el nombre en negrita
        if (!isOpen) plugIcon.setOpacity(0.35);
        setContextMenu(panel.panelMenu.getConnectionContextMenu(getTreeItem(), isOpen));
        // conexiones de motores distintos con nombres parecidos: la placa del motor delante del nombre lo aclara
        String dbEngine = getTrimmedString(connection.get(ConnectionsKeyEnum.DB_ENGINE));
        if (dbEngine.isEmpty()) dbEngine = DbEngineEnum.DEFAULT;
        HBox row = new HBox(6, plugIcon, EngineIcon.getInstance().getIcon(dbEngine), nameLabel);
        row.setAlignment(Pos.CENTER_LEFT);
        if (getBool(connection.get(ConnectionsKeyEnum.IS_PRODUCTION))) {
            Label productionLabel = new Label(__("PROD"));
            productionLabel.getStyleClass().add(SharedStyleEnum.PRODUCTION_BADGE);
            row.getChildren().add(productionLabel);
        }

        setTooltip(new Tooltip(__(
            "{0}\n{1}@{2}:{3}\n{4}",
            __(DbEngineEnum.LABELS.getOrDefault(dbEngine, dbEngine)),
            getTrimmedString(connection.get(ConnectionsKeyEnum.USER_NAME)),
            getTrimmedString(connection.get(ConnectionsKeyEnum.HOST)),
            getTrimmedString(connection.get(ConnectionsKeyEnum.PORT)),
            isOpen ? __("Conectada") : __("Sin conexión")
        )));
        if (!isOpen) {
            Label stateLabel = new Label(__("sin conexión"));
            stateLabel.getStyleClass().add("connection-state");
            row.getChildren().add(stateLabel);
        }
        setText(null);
        setGraphic(row);
    }
}
