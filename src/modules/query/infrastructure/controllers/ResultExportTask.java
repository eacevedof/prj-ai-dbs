package modules.query.infrastructure.controllers;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Callable;

import javafx.concurrent.Task;

import static core.config.Global.__;

import modules.query.application.exportresult.ExportResultDto;
import modules.query.application.exportresult.ExportResultResultDto;
import modules.query.application.exportresult.ExportResultService;

/**
 * La exportacion del dialogo "Exportar como" (ResultExportDialogController) en segundo plano: si se incluye, lee antes
 * el CREATE TABLE de la tabla y luego escribe el fichero (ExportResultService). Su mensaje dice por donde va.
 */
final class ResultExportTask extends Task<ExportResultResultDto> {

    private final Map<String, Object> exportPrimitives;
    private final Callable<String> createTableSqlLoader;
    private final String mappedTableName;
    private final int rowCount;

    /**
     * @param createTableSqlLoader null si no se incluye el CREATE TABLE
     */
    ResultExportTask(Map<String, Object> exportPrimitives, Callable<String> createTableSqlLoader, String mappedTableName, int rowCount) {
        this.exportPrimitives = exportPrimitives;
        this.createTableSqlLoader = createTableSqlLoader;
        this.mappedTableName = mappedTableName;
        this.rowCount = rowCount;
    }

    @Override
    protected ExportResultResultDto call() throws Exception {
        String createTableSql = "";
        if (createTableSqlLoader != null) {
            updateMessage(__("Leyendo el CREATE TABLE de {0}...", mappedTableName));
            createTableSql = createTableSqlLoader.call();
        }
        updateMessage(__("Exportando {0} fila(s) a {1}...", rowCount, exportPrimitives.get("filePath")));
        Map<String, Object> primitives = new HashMap<>(exportPrimitives);
        primitives.put("createTableSql", createTableSql);
        return ExportResultService.getInstance().invoke(ExportResultDto.fromPrimitives(primitives));
    }
}
