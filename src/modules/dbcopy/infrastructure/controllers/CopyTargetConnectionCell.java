package modules.dbcopy.infrastructure.controllers;

import java.util.Map;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.layout.HBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import modules.shared.domain.enums.SharedStyleEnum;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.views.EngineIcon;

/**
 * Una conexion destino del dialogo de copiar BD (CopyDatabaseDialogController): cuadradito de color + nombre de la
 * conexion (+ PROD), como en el panel.
 */
final class CopyTargetConnectionCell extends ListCell<Map<String, Object>> {

    private static final String NO_COLOR_HEX = "#9e9e9e";

    @Override
    protected void updateItem(Map<String, Object> connection, boolean isEmpty) {
        super.updateItem(connection, isEmpty);
        if (isEmpty || connection == null) {
            setText(null);
            setGraphic(null);
            return;
        }
        String colorHex = getTrimmedString(connection.get(ConnectionsKeyEnum.COLOR_HEX));
        Rectangle colorRectangle = new Rectangle(12, 12, Color.web(colorHex.isEmpty() ? NO_COLOR_HEX : colorHex));
        Node engineIcon = EngineIcon.getInstance().getIcon(getTrimmedString(connection.get(ConnectionsKeyEnum.DB_ENGINE)));
        HBox graphic = new HBox(6, colorRectangle, engineIcon);
        graphic.setAlignment(Pos.CENTER_LEFT);
        if (getBool(connection.get(ConnectionsKeyEnum.IS_PRODUCTION))) {
            Label productionLabel = new Label(__("PROD"));
            productionLabel.getStyleClass().add(SharedStyleEnum.PRODUCTION_BADGE);
            graphic.getChildren().add(productionLabel);
        }
        // el nombre como texto de la celda (no un Label dentro): asi toma el color de la lista y del boton
        setMnemonicParsing(false);
        setText(getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_NAME)));
        setGraphic(graphic);
    }
}
