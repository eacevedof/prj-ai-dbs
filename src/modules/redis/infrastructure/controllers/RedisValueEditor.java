package modules.redis.infrastructure.controllers;

import java.util.List;
import java.util.Map;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.scene.control.Button;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.redis.domain.enums.RedisKeyEnum;
import modules.redis.application.getkeyvalue.GetKeyValueResultDto;

/**
 * El valor de la clave elegida en RedisTabController y su barra de edicion: la tabla de elementos, que campos se ven
 * segun el tipo y el cambio (ChangeKeyService) que sale de lo escrito al guardar o quitar.
 */
final class RedisValueEditor {

    private final TableView<List<String>> valueTableView;
    private final TextArea stringValueArea;
    private final HBox editBar;
    private final TextField itemFieldField;
    private final TextField itemValueField;
    private final TextField itemScoreField;
    private final Button saveItemButton;
    private final Button removeItemButton;

    RedisValueEditor(
        TableView<List<String>> valueTableView,
        TextArea stringValueArea,
        HBox editBar,
        List<TextField> itemFields,
        Button saveItemButton,
        Button removeItemButton
    ) {
        this.valueTableView = valueTableView;
        this.stringValueArea = stringValueArea;
        this.editBar = editBar;
        this.itemFieldField = itemFields.get(0);
        this.itemValueField = itemFields.get(1);
        this.itemScoreField = itemFields.get(2);
        this.saveItemButton = saveItemButton;
        this.removeItemButton = removeItemButton;
    }

    void fillTable(GetKeyValueResultDto keyValue) {
        valueTableView.getColumns().clear();
        List<String> columns = keyValue.getColumns();
        for (int i = 0; i < columns.size(); i++) {
            int columnIndex = i;
            TableColumn<List<String>, String> tableColumn = new TableColumn<>(__(columns.get(i)));
            tableColumn.setCellValueFactory(cellData -> new ReadOnlyStringWrapper(
                columnIndex < cellData.getValue().size() ? cellData.getValue().get(columnIndex) : ""
            ));
            tableColumn.setPrefWidth(i == columns.size() - 1 ? 420 : 200);
            valueTableView.getColumns().add(tableColumn);
        }
        valueTableView.getItems().setAll(keyValue.getRows());
    }

    /**
     * Que se puede editar en cada tipo: hash campo+valor, list valor (y el indice de la fila elegida), set miembro,
     * zset miembro+score, string el texto entero. Los streams solo se leen.
     */
    void configureEditBar(GetKeyValueResultDto keyValue) {
        String type = keyValue.getType();
        boolean isEditable = !RedisKeyEnum.TYPE_STREAM.equals(type) && !keyValue.isBinary();
        editBar.setVisible(isEditable);
        editBar.setManaged(isEditable);
        if (!isEditable) return;
        boolean isString = RedisKeyEnum.TYPE_STRING.equals(type);
        boolean hasField = RedisKeyEnum.TYPE_HASH.equals(type) || RedisKeyEnum.TYPE_LIST.equals(type);
        itemFieldField.setVisible(hasField);
        itemFieldField.setManaged(hasField);
        itemFieldField.setPromptText(RedisKeyEnum.TYPE_LIST.equals(type) ? __("índice (vacío = añadir al final)") : __("campo"));
        itemValueField.setVisible(!isString);
        itemValueField.setManaged(!isString);
        itemValueField.setPromptText(RedisKeyEnum.TYPE_SET.equals(type) || RedisKeyEnum.TYPE_ZSET.equals(type) ? __("miembro") : __("valor"));
        boolean isZset = RedisKeyEnum.TYPE_ZSET.equals(type);
        itemScoreField.setVisible(isZset);
        itemScoreField.setManaged(isZset);
        removeItemButton.setVisible(!isString);
        removeItemButton.setManaged(!isString);
        saveItemButton.setText(isString ? __("Guardar valor") : __("Guardar"));
        itemFieldField.clear();
        itemValueField.clear();
        itemScoreField.clear();
    }

    void fillEditFields(String type, List<String> row) {
        if (row == null) return;
        switch (type) {
            case RedisKeyEnum.TYPE_HASH, RedisKeyEnum.TYPE_LIST -> {
                itemFieldField.setText(row.get(0));
                itemValueField.setText(row.size() > 1 ? row.get(1) : "");
            }
            case RedisKeyEnum.TYPE_SET -> itemValueField.setText(row.get(0));
            case RedisKeyEnum.TYPE_ZSET -> {
                itemValueField.setText(row.get(0));
                itemScoreField.setText(row.size() > 1 ? row.get(1) : "");
            }
            default -> {
            }
        }
    }

    /**
     * Guardar: el valor entero de un string o el elemento escrito; null si el tipo no se edita.
     */
    Map<String, Object> getSaveChange(String type) {
        return switch (type) {
            case RedisKeyEnum.TYPE_STRING -> Primitives.of("operation", RedisKeyEnum.OP_STRING_SET, "value", stringValueArea.getText());
            case RedisKeyEnum.TYPE_HASH -> Primitives.of("operation", RedisKeyEnum.OP_HASH_SET, "field", itemFieldField.getText(), "value", itemValueField.getText());
            case RedisKeyEnum.TYPE_LIST -> itemFieldField.getText().isBlank()
                ? Primitives.of("operation", RedisKeyEnum.OP_LIST_PUSH, "value", itemValueField.getText())
                : Primitives.of("operation", RedisKeyEnum.OP_LIST_SET, "index", itemFieldField.getText(), "value", itemValueField.getText());
            case RedisKeyEnum.TYPE_SET -> Primitives.of("operation", RedisKeyEnum.OP_SET_ADD, "value", itemValueField.getText());
            case RedisKeyEnum.TYPE_ZSET -> Primitives.of("operation", RedisKeyEnum.OP_ZSET_ADD, "value", itemValueField.getText(), "score", itemScoreField.getText());
            default -> null;
        };
    }

    /**
     * Quitar: el elemento de la fila elegida o, sin fila, el escrito; null si el tipo no tiene elementos.
     */
    Map<String, Object> getRemoveChange(String type) {
        List<String> selectedRow = valueTableView.getSelectionModel().getSelectedItem();
        return switch (type) {
            case RedisKeyEnum.TYPE_HASH -> Primitives.of("operation", RedisKeyEnum.OP_HASH_DELETE, "field", selectedRow != null ? selectedRow.get(0) : itemFieldField.getText());
            case RedisKeyEnum.TYPE_LIST -> Primitives.of("operation", RedisKeyEnum.OP_LIST_REMOVE, "value", selectedRow != null ? selectedRow.get(1) : itemValueField.getText());
            case RedisKeyEnum.TYPE_SET -> Primitives.of("operation", RedisKeyEnum.OP_SET_REMOVE, "value", selectedRow != null ? selectedRow.get(0) : itemValueField.getText());
            case RedisKeyEnum.TYPE_ZSET -> Primitives.of("operation", RedisKeyEnum.OP_ZSET_REMOVE, "value", selectedRow != null ? selectedRow.get(0) : itemValueField.getText());
            default -> null;
        };
    }
}
