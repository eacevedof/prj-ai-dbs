package modules.workspace.infrastructure.controllers;

import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;

import modules.shared.domain.enums.SharedStyleEnum;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;

/**
 * La cabecera de la pestaña de una conexion en la ventana (MainWindowController): el color de la conexion de fondo
 * (feature 2: produccion en rojo, preproduccion en amarillo...), el nombre en blanco o negro segun lo claro que sea, la
 * marca PROD y user@host en el tooltip.
 */
final class ConnectionTabHeaderView {

    private static final double LIGHT_COLOR_LUMINANCE = 0.6;
    // la separacion entre el nombre y PROD en la pestaña
    private static final double CONNECTION_TAB_HEADER_SPACING = 6;

    void setConnectionTabHeader(Tab connectionTab, Map<String, Object> connection) {
        String connectionName = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME));
        Label nameLabel = new Label(connectionName);
        nameLabel.setMnemonicParsing(false);
        HBox header = new HBox(CONNECTION_TAB_HEADER_SPACING, nameLabel);
        header.setAlignment(Pos.CENTER_LEFT);

        String colorHex = getTrimmedString(connection.get(ConnectionsKeyEnum.COLOR_HEX));
        if (!colorHex.isEmpty()) {
            Color color = Color.web(colorHex);
            connectionTab.setStyle("-fx-background-color: " + colorHex + ";");
            nameLabel.setTextFill(getBrightness(color) > LIGHT_COLOR_LUMINANCE ? Color.BLACK : Color.WHITE);
        }
        if (getBool(connection.get(ConnectionsKeyEnum.IS_PRODUCTION))) {
            Label productionLabel = new Label(__("PROD"));
            productionLabel.getStyleClass().add(SharedStyleEnum.PRODUCTION_BADGE);
            header.getChildren().add(productionLabel);
        }

        connectionTab.setGraphic(header);
        connectionTab.setTooltip(new Tooltip(
            getTrimmedString(connection.get(ConnectionsKeyEnum.USER_NAME)) + "@"
                + getTrimmedString(connection.get(ConnectionsKeyEnum.HOST)) + ":"
                + getTrimmedString(connection.get(ConnectionsKeyEnum.PORT))
        ));
    }

    private double getBrightness(Color color) {
        return 0.299 * color.getRed() + 0.587 * color.getGreen() + 0.114 * color.getBlue();
    }
}
