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
import modules.dbcopy.application.exportsqldump.ExportSqlDumpResultDto;
import modules.dbcopy.infrastructure.views.DbCopyObjectTypeView;

/**
 * El resumen de un volcado SQL (SqlDumpDialogController): el fichero y, objeto a objeto, OK o ERROR con su mensaje y
 * las filas de cada tabla, en una ventana aparte.
 */
final class SqlDumpSummaryView {

    void show(Window owner, ExportSqlDumpResultDto exportSqlDumpResultDto) {
        StringBuilder summary = new StringBuilder(exportSqlDumpResultDto.getFilePath()).append("\n\n");
        for (Map<String, Object> object : exportSqlDumpResultDto.getObjects()) {
            boolean isOk = getBool(object.get(DbCopyKeyEnum.IS_OK));
            String objectType = getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_TYPE));
            summary.append(String.format("%-7s", isOk ? __("OK") : __("ERROR"))).append(DbCopyObjectTypeView.getInstance().getTypeName(objectType)).append(" ").append(getTrimmedString(object.get(DbCopyKeyEnum.OBJECT_NAME)));
            if (DbCopyObjectTypeEnum.TABLE.equals(objectType) && object.get(DbCopyKeyEnum.COPIED_ROWS) instanceof Number dumpedRows) {
                summary.append("  ").append(__("({0} filas)", String.format("%,d", dumpedRows.longValue())));
            }
            String message = getTrimmedString(object.get(DbCopyKeyEnum.MESSAGE));
            if (!message.isEmpty()) summary.append("\n       ").append(message.replace("\n", "\n       "));
            summary.append("\n");
        }
        TextArea summaryTextArea = new TextArea(summary.toString());
        summaryTextArea.setEditable(false);
        summaryTextArea.getStyleClass().add(SharedStyleEnum.RESULT_TEXT);
        Stage summaryStage = new Stage();
        summaryStage.initOwner(owner);
        summaryStage.setTitle(__("Resumen del volcado"));
        Scene summaryScene = new Scene(summaryTextArea, 640, 400);
        ThemeComponent.getInstance().applyTo(summaryScene);
        summaryStage.setScene(summaryScene);
        summaryStage.show();
    }
}
