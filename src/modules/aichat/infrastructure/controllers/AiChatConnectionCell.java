package modules.aichat.infrastructure.controllers;

import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;

import modules.shared.domain.enums.SharedStyleEnum;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatUiEnum;

/**
 * La fila de la lista: casilla, nombre, motor, "Escritura IA" y la marca PROD en produccion.
 */
final class AiChatConnectionCell extends ListCell<AiChatConnectionRow> {

    @Override
    protected void updateItem(AiChatConnectionRow aiChatConnectionRow, boolean isEmpty) {
        super.updateItem(aiChatConnectionRow, isEmpty);
        if (isEmpty || aiChatConnectionRow == null) {
            setGraphic(null);
            return;
        }
        CheckBox checkBox = new CheckBox(aiChatConnectionRow.name());
        checkBox.setSelected(aiChatConnectionRow.selected().get());
        checkBox.setOnAction(event -> aiChatConnectionRow.selected().set(checkBox.isSelected()));
        Label engineLabel = new Label(aiChatConnectionRow.engine());
        engineLabel.getStyleClass().add(SharedStyleEnum.ENGINE_BADGE);
        CheckBox writeCheckBox = new CheckBox(__("Escritura IA"));
        writeCheckBox.setSelected(aiChatConnectionRow.writeSelected().get());
        writeCheckBox.setOnAction(event -> aiChatConnectionRow.writeSelected().set(writeCheckBox.isSelected()));
        writeCheckBox.setTooltip(new Tooltip(aiChatConnectionRow.isProduction()
            ? __("Producción: la IA pregunta antes de cada escritura")
            : __("Marcado: la IA escribe sin preguntar. Desmarcado: pregunta antes de escribir")));
        HBox graphic = new HBox(AiChatUiEnum.ROW_SPACING, checkBox, engineLabel, writeCheckBox);
        if (aiChatConnectionRow.isProduction()) {
            Label productionLabel = new Label(__("PROD"));
            productionLabel.getStyleClass().add(SharedStyleEnum.PRODUCTION_BADGE);
            graphic.getChildren().add(productionLabel);
        }
        setGraphic(graphic);
    }
}
