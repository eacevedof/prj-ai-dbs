package modules.redis.infrastructure.controllers;

import java.util.Map;

import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;

import static core.config.Global.__;

import modules.redis.domain.enums.RedisKeyEnum;

/**
 * El dialogo "Nueva clave" de RedisTabController: nombre, tipo y su primer elemento (un hash necesita campo; un zset,
 * score) y caducidad opcional.
 */
final class RedisNewKeyDialog {

    /**
     * Lo escrito (key, type, field, value, score, ttlSeconds, sin recortar); null si se cancela.
     */
    Map<String, Object> askNewKey(String keyPrefix, Window owner) {
        TextField keyField = new TextField(keyPrefix);
        ComboBox<String> typeComboBox = new ComboBox<>();
        typeComboBox.getItems().setAll(RedisKeyEnum.CREATABLE_TYPES);
        typeComboBox.setValue(RedisKeyEnum.TYPE_STRING);
        TextField fieldField = new TextField();
        fieldField.setPromptText(__("campo"));
        TextArea valueArea = new TextArea();
        valueArea.setPrefRowCount(4);
        valueArea.setWrapText(true);
        TextField scoreField = new TextField("0");
        TextField ttlField = new TextField();
        ttlField.setPromptText(__("vacío = no caduca"));
        fieldField.disableProperty().bind(typeComboBox.valueProperty().isNotEqualTo(RedisKeyEnum.TYPE_HASH));
        scoreField.disableProperty().bind(typeComboBox.valueProperty().isNotEqualTo(RedisKeyEnum.TYPE_ZSET));

        GridPane formGrid = new GridPane();
        formGrid.setHgap(8);
        formGrid.setVgap(8);
        formGrid.addRow(0, new Label(__("Clave")), keyField);
        formGrid.addRow(1, new Label(__("Tipo")), typeComboBox);
        formGrid.addRow(2, new Label(__("Campo (hash)")), fieldField);
        formGrid.addRow(3, new Label(__("Valor")), valueArea);
        formGrid.addRow(4, new Label(__("Score (zset)")), scoreField);
        formGrid.addRow(5, new Label(__("Caduca en (s)")), ttlField);

        Dialog<ButtonType> newKeyDialog = new Dialog<>();
        ThemeComponent.getInstance().applyTo(newKeyDialog);
        newKeyDialog.setTitle(__("Nueva clave"));
        newKeyDialog.getDialogPane().setContent(formGrid);
        newKeyDialog.getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        if (owner != null) newKeyDialog.initOwner(owner);
        newKeyDialog.setOnShown(event -> keyField.requestFocus());
        if (newKeyDialog.showAndWait().filter(ButtonType.OK::equals).isEmpty()) return null;
        return Primitives.of(
            "key", keyField.getText(),
            "type", typeComboBox.getValue(),
            "field", fieldField.getText(),
            "value", valueArea.getText(),
            "score", scoreField.getText(),
            "ttlSeconds", ttlField.getText()
        );
    }
}
