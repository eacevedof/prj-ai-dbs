package modules.query.infrastructure.controllers;

import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.TransferMode;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.views.SqlCodeArea;

import core.boot.ErrorLogComponent;

import modules.settings.domain.enums.SettingsKeyEnum;
import modules.settings.application.getsetting.GetSettingDto;
import modules.settings.application.getsetting.GetSettingService;

/**
 * Lo que hace el editor de la pestaña de query (QueryTabController) con el raton: copiar al seleccionar y soltar lo
 * que se arrastra desde el arbol.
 */
final class QueryEditorGestures {

    private final SqlCodeArea sqlCodeArea;

    QueryEditorGestures(SqlCodeArea sqlCodeArea) {
        this.sqlCodeArea = sqlCodeArea;
    }

    void install() {
        sqlCodeArea.addEventHandler(MouseEvent.MOUSE_RELEASED, this::onEditorMouseReleased);
        installDropFromTree();
    }

    /**
     * Copiar al seleccionar (como las terminales de Linux): al soltar el boton con algo seleccionado, al portapapeles
     * como texto plano. Se apaga en Ver > Copiar al seleccionar con el ratón (ajuste copy_on_select, activado por defecto).
     */
    private void onEditorMouseReleased(MouseEvent mouseEvent) {
        if (mouseEvent.getButton() != MouseButton.PRIMARY || sqlCodeArea.getSelectedText().isEmpty()) return;
        if (!isCopyOnSelectOn()) return;
        sqlCodeArea.copySelectionAsPlainText();
    }

    /**
     * Si no se puede leer el ajuste no se copia: el portapapeles no se pisa sin querer (y queda en errors.log).
     */
    private boolean isCopyOnSelectOn() {
        try {
            String copyOnSelect = GetSettingService.getInstance().invoke(
                GetSettingDto.fromPrimitives(Primitives.of("settingKey", SettingsKeyEnum.COPY_ON_SELECT))
            ).getSettingValue();
            return SettingsKeyEnum.COPY_ON_SELECT_ON.equals(copyOnSelect);
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), e);
            return false;
        }
    }

    /**
     * Lo que se arrastra desde el arbol (el nombre de una BD, tabla o columna) se suelta donde esta el raton, con el
     * cursor siguiendolo mientras se arrastra.
     */
    private void installDropFromTree() {
        sqlCodeArea.setOnDragOver(dragEvent -> {
            if (dragEvent.getGestureSource() == sqlCodeArea || !dragEvent.getDragboard().hasString()) return;
            dragEvent.acceptTransferModes(TransferMode.COPY);
            sqlCodeArea.displaceCaret(sqlCodeArea.hit(dragEvent.getX(), dragEvent.getY()).getInsertionIndex());
            dragEvent.consume();
        });
        sqlCodeArea.setOnDragDropped(dragEvent -> {
            if (!dragEvent.getDragboard().hasString()) return;
            int insertionIndex = sqlCodeArea.hit(dragEvent.getX(), dragEvent.getY()).getInsertionIndex();
            sqlCodeArea.insertText(insertionIndex, dragEvent.getDragboard().getString());
            sqlCodeArea.moveTo(insertionIndex + dragEvent.getDragboard().getString().length());
            sqlCodeArea.requestFocus();
            dragEvent.setDropCompleted(true);
            dragEvent.consume();
        });
    }
}
