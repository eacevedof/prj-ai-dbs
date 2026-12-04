package modules.aichat.infrastructure.controllers;

import javafx.scene.control.TextArea;

import modules.aichat.domain.enums.AiChatUiEnum;

/**
 * Un texto de la conversacion (o el SQL de un permiso): solo lectura, con saltos de linea y una altura que se ajusta al
 * numero de lineas.
 */
final class AiChatMessageArea extends TextArea {

    AiChatMessageArea(String text) {
        super(text);
        setEditable(false);
        setWrapText(true);
        setPrefRowCount(Math.min(
            AiChatUiEnum.MAX_TEXT_ROWS,
            Math.max(AiChatUiEnum.MIN_TEXT_ROWS, text.split(AiChatUiEnum.LINE_SEPARATOR, -1).length)
        ));
        setMaxWidth(Double.MAX_VALUE);
    }
}
