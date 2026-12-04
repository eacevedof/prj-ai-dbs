package modules.aichat.infrastructure.controllers;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import javafx.application.Platform;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Modality;
import javafx.stage.Window;

import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatUiEnum;

/**
 * La IA quiere escribir: conexion, BD y el SQL exacto. "No" es el boton por defecto (un Intro de mas no escribe). En
 * produccion no se ofrece "toda la conversacion". Si el servicio deja de esperar (Parar), el dialogo se cierra.
 */
final class AiChatWriteApprovalDialog {

    private AiChatWriteApprovalDialog() {
    }

    static AiChatWriteApprovalDialog getInstance() {
        return new AiChatWriteApprovalDialog();
    }

    /**
     * Pregunta y completa el futuro con AiChatConfigEnum.WRITE_ONCE, WRITE_CONVERSATION o WRITE_DENIED.
     * @param writeRequest AiChatKeyEnum CONNECTION_NAME, DATABASE_NAME, SQL_QUERY e IS_PRODUCTION
     */
    void ask(Window owner, Map<String, Object> writeRequest, CompletableFuture<String> approval) {
        if (approval.isDone()) return;
        boolean isProduction = Primitives.getBool(writeRequest.get(AiChatKeyEnum.IS_PRODUCTION));
        String databaseName = String.valueOf(writeRequest.get(AiChatKeyEnum.DATABASE_NAME));
        String databaseLabel = databaseName.isEmpty() ? __("(por defecto)") : databaseName;
        String sql = String.valueOf(writeRequest.get(AiChatKeyEnum.SQL_QUERY));

        ButtonType onceButtonType = new ButtonType(__("Solo esta vez"), ButtonBar.ButtonData.OK_DONE);
        ButtonType conversationButtonType = new ButtonType(__("Permitir en {0} toda la conversación", databaseLabel), ButtonBar.ButtonData.OTHER);
        ButtonType denyButtonType = new ButtonType(__("No"), ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alert = new Alert(isProduction ? Alert.AlertType.WARNING : Alert.AlertType.CONFIRMATION);
        alert.getButtonTypes().setAll(isProduction
            ? List.of(onceButtonType, denyButtonType)
            : List.of(onceButtonType, conversationButtonType, denyButtonType));
        alert.initOwner(owner);
        alert.initModality(Modality.WINDOW_MODAL);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setTitle(__("La IA quiere escribir"));
        String headerText = __("Conexión: {0} · BD: {1}", writeRequest.get(AiChatKeyEnum.CONNECTION_NAME), databaseLabel);
        alert.setHeaderText(isProduction ? headerText + AiChatUiEnum.LINE_SEPARATOR + __("Producción: se confirma cada escritura") : headerText);
        alert.getDialogPane().setContent(new AiChatMessageArea(sql));
        for (ButtonType buttonType : alert.getButtonTypes()) {
            ((Button) alert.getDialogPane().lookupButton(buttonType)).setDefaultButton(buttonType == denyButtonType);
        }
        if (isProduction) {
            alert.getDialogPane().getStyleClass().add(SharedStyleEnum.PRODUCTION_ALERT);
        }
        approval.whenComplete((decision, throwable) -> Platform.runLater(alert::close));

        ButtonType chosen = alert.showAndWait().orElse(denyButtonType);
        if (chosen == onceButtonType) approval.complete(AiChatConfigEnum.WRITE_ONCE);
        else if (chosen == conversationButtonType) approval.complete(AiChatConfigEnum.WRITE_CONVERSATION);
        else approval.complete(AiChatConfigEnum.WRITE_DENIED);
    }
}
