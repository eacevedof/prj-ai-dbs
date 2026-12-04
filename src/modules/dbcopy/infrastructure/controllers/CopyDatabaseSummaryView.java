package modules.dbcopy.infrastructure.controllers;

import java.util.Map;

import javafx.scene.Scene;
import javafx.scene.control.TextArea;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.dbcopy.domain.enums.DbCopyKeyEnum;
import modules.dbcopy.domain.enums.DbCopyObjectTypeEnum;
import modules.dbcopy.application.copydatabase.CopyDatabaseResultDto;
import modules.dbcopy.infrastructure.views.DbCopyObjectTypeView;

/**
 * El resumen de una copia (CopyDatabaseDialogController): objeto a objeto, OK o ERROR con su mensaje y las filas de
 * cada tabla, en una ventana aparte; y el primer error, para verlo en la barra sin abrirlo.
 */
final class CopyDatabaseSummaryView {

    void show(Window owner, CopyDatabaseResultDto copyDatabaseResultDto) {
        StringBuilder summary = new StringBuilder();
        for (Map<String, Object> object : copyDatabaseResultDto.getObjects()) {
            boolean isOk = getBool(object.get(DbCopyKeyEnum.IS_OK));
            String objectType = getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_TYPE));
            summary.append(String.format("%-7s", isOk ? __("OK") : __("ERROR")))
                .append(DbCopyObjectTypeView.getInstance().getTypeName(objectType)).append(" ")
                .append(getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_NAME)));
            if (DbCopyObjectTypeEnum.TABLE.equals(objectType) && object.get(DbCopyKeyEnum.COPIED_ROWS) instanceof Number copiedRows) {
                summary.append("  ").append(__("({0} filas)", String.format("%,d", copiedRows.longValue())));
            }
            String message = getTrimmedString(object.get(DbCopyKeyEnum.MESSAGE));
            if (!message.isEmpty()) summary.append("\n       ").append(message.replace("\n", "\n       "));
            summary.append("\n");
        }
        if (copyDatabaseResultDto.isCancelled()) summary.append("\n").append(__("Copia parada antes de acabar.")).append("\n");
        TextArea summaryTextArea = new TextArea(summary.toString());
        summaryTextArea.setEditable(false);
        summaryTextArea.getStyleClass().add(SharedStyleEnum.RESULT_TEXT);
        Stage summaryStage = new Stage();
        summaryStage.initOwner(owner);
        summaryStage.setTitle(__("Resumen de la copia"));
        Scene summaryScene = new Scene(summaryTextArea, 640, 400);
        ThemeComponent.getInstance().applyTo(summaryScene);
        summaryStage.setScene(summaryScene);
        summaryStage.show();
    }

    /**
     * El primer objeto que fallo con su mensaje, para verlo sin abrir el resumen.
     */
    String getFirstError(CopyDatabaseResultDto copyDatabaseResultDto) {
        for (Map<String, Object> object : copyDatabaseResultDto.getObjects()) {
            if (getBool(object.get(DbCopyKeyEnum.IS_OK))) continue;
            return DbCopyObjectTypeView.getInstance().getTypeName(getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_TYPE))) + " "
                + getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_NAME)) + ": " + getTrimmedString(object.get(DbCopyKeyEnum.MESSAGE));
        }
        return "";
    }
}
