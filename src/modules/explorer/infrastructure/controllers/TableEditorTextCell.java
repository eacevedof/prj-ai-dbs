package modules.explorer.infrastructure.controllers;

import java.util.function.Predicate;

import javafx.scene.control.TableCell;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

/**
 * Una celda de texto que guarda lo escrito con Intro y tambien al salir de ella (la de JavaFX lo pierde). Las
 * filas que no se pueden editar (columna calculada) no entran en edicion.
 */
final class TableEditorTextCell<S> extends TableCell<S, String> {

    final TextField textField = new TextField();
    final Predicate<S> isEditable;

    TableEditorTextCell(Predicate<S> isEditable) {
        this.isEditable = isEditable;
        textField.setOnAction(event -> commitEdit(textField.getText()));
        textField.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (!isFocused && isEditing()) commitEdit(textField.getText());
        });
        textField.setOnKeyPressed(keyEvent -> {
            if (keyEvent.getCode() == KeyCode.ESCAPE) cancelEdit();
        });
    }

    @Override
    public void startEdit() {
        S rowItem = getTableRow() == null ? null : getTableRow().getItem();
        if (rowItem == null || !isEditable.test(rowItem)) return;
        super.startEdit();
        textField.setText(getItem() == null ? "" : getItem());
        setText(null);
        setGraphic(textField);
        textField.requestFocus();
        textField.selectAll();
    }

    @Override
    public void cancelEdit() {
        super.cancelEdit();
        setText(getItem());
        setGraphic(null);
    }

    @Override
    protected void updateItem(String item, boolean isEmpty) {
        super.updateItem(item, isEmpty);
        if (isEmpty) {
            setText(null);
            setGraphic(null);
            return;
        }
        if (isEditing()) {
            textField.setText(item);
            setText(null);
            setGraphic(textField);
            return;
        }
        setText(item);
        setGraphic(null);
    }
}
