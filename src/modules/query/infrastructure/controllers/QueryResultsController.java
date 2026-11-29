package modules.query.infrastructure.controllers;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javafx.scene.control.Tab;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.services.SqlDialect;
import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import static core.config.Global.__;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.domain.enums.QueryMessageEnum;
import modules.query.domain.entities.SelectSourceTableEntity;
import modules.query.domain.services.EditableSelectDetector;
import modules.query.application.executequery.ExecuteQueryResultDto;
import modules.query.infrastructure.components.ResultTextFormatter;
import modules.query.infrastructure.views.ResultGridPane;

/**
 * El resultado de la pestaña de query (QueryTabController): una rejilla por result set (editable si el SELECT es de una
 * sola tabla), el texto plano y los Mensajes. El texto buscado y las columnas ocultas se conservan al volver a ejecutar.
 */
final class QueryResultsController {

    private static final int MAX_SQL_IN_MESSAGES = 300;

    private final QueryTabController queryTab;
    private String gridSearchText = "";
    private final Set<String> hiddenColumnNames = new HashSet<>();

    QueryResultsController(QueryTabController queryTab) {
        this.queryTab = queryTab;
    }

    List<EditableResultController> getEditableResultControllers() {
        return queryTab.resultTabPane.getTabs().stream()
            .filter(tab -> tab.getContent() instanceof EditableResultController)
            .map(tab -> (EditableResultController) tab.getContent())
            .toList();
    }

    @SuppressWarnings("unchecked")
    void showResults(ExecuteQueryResultDto executeQueryResultDto) {
        clearGridTabs();
        StringBuilder resultText = new StringBuilder();
        StringBuilder messagesText = new StringBuilder();
        ResultTextFormatter resultTextFormatter = ResultTextFormatter.getInstance();
        boolean hasError = false;
        int resultSetNumber = 0;
        int totalRows = 0;

        for (Map<String, Object> result : executeQueryResultDto.getResults()) {
            String sql = getTrimmedString(result.get(QueryKeyEnum.SQL));
            messagesText.append(__("Query: {0}", getShortSql(sql))).append('\n');

            String errorMessage = getTrimmedString(result.get(QueryKeyEnum.ERROR_MESSAGE));
            if (!errorMessage.isEmpty()) {
                hasError = true;
                messagesText.append(errorMessage).append("\n\n");
                continue;
            }

            if (getBool(result.get(QueryKeyEnum.HAS_RESULT_SET))) {
                resultSetNumber++;
                List<String> columnNames = (List<String>) result.get(QueryKeyEnum.COLUMN_NAMES);
                List<List<String>> rows = (List<List<String>>) result.get(QueryKeyEnum.ROWS);
                totalRows += rows.size();
                addGridTab(resultSetNumber, sql, executeQueryResultDto.getCurrentDatabase(), columnNames, rows);
                resultText.append(sql).append('\n').append(resultTextFormatter.getTable(columnNames, rows))
                    .append(__("{0} fila(s)", rows.size())).append("\n\n");
                messagesText.append(__("{0} fila(s) devueltas", rows.size()));
                if (getBool(result.get(QueryKeyEnum.IS_TRUNCATED))) {
                    messagesText.append(" ").append(__("(cortado en Máx. filas)"));
                }
            }
            else {
                messagesText.append(__("{0} fila(s) afectadas", getInt(result.get(QueryKeyEnum.AFFECTED_ROWS))));
            }
            messagesText.append('\n').append(__("Tiempo: {0} ms", getTrimmedString(result.get(QueryKeyEnum.ELAPSED_MS)))).append("\n\n");
        }
        if (executeQueryResultDto.isCancelled()) {
            messagesText.append(__(QueryMessageEnum.CANCELLED_BY_USER)).append('\n');
        }

        queryTab.resultTextArea.setText(resultText.toString());
        queryTab.messagesTextArea.setText(messagesText.toString());
        if (hasError || executeQueryResultDto.isCancelled() || resultSetNumber == 0) {
            queryTab.resultTabPane.getSelectionModel().select(queryTab.messagesTab);
        }
        else {
            queryTab.resultTabPane.getSelectionModel().selectFirst();
        }

        String status = hasError ? __("Error") : executeQueryResultDto.isCancelled() ? __("Cancelado") : __("{0} fila(s)", totalRows);
        String reloadPrefix = queryTab.statusAfterReload.isEmpty() ? "" : queryTab.statusAfterReload + " · ";
        queryTab.statusAfterReload = "";
        queryTab.statusLabel.setText(reloadPrefix + status + " · " + executeQueryResultDto.getElapsedMs() + " ms");
        queryTab.onActiveDatabaseChanged.accept(executeQueryResultDto.getCurrentDatabase());
    }

    private String getShortSql(String sql) {
        String oneLine = sql.replaceAll("\\s+", " ");
        return oneLine.length() <= MAX_SQL_IN_MESSAGES ? oneLine : oneLine.substring(0, MAX_SQL_IN_MESSAGES) + "...";
    }

    void clearGridTabs() {
        queryTab.resultTabPane.getTabs().removeIf(tab -> tab != queryTab.textTab && tab != queryTab.messagesTab && tab != queryTab.historyTab);
    }

    /**
     * Una rejilla por result set, delante de Texto y Mensajes. El texto buscado y las columnas ocultas se guardan en la
     * pestaña: al volver a ejecutar, la rejilla nueva sale igual filtrada (feature 42).
     * Si el SELECT es de una sola tabla, se edita como en SQLyog (EditableResultController), en la sesion de editar de la
     * pestaña ("<sesion>:edit", se cierra con ella): asi guardar no se mezcla con una transaccion abierta a mano.
     */
    private void addGridTab(int resultSetNumber, String sql, String currentDatabase, List<String> columnNames, List<List<String>> rows) {
        // copias mutables: la rejilla editable cambia las filas en sitio
        List<List<String>> gridRows = new ArrayList<>(rows.size());
        for (List<String> row : rows) {
            gridRows.add(new ArrayList<>(row));
        }
        ResultGridPane resultGridPane = ResultGridPane.getInstance(columnNames, gridRows, gridSearchText, hiddenColumnNames);
        resultGridPane.setOnSearchChanged(searchText -> gridSearchText = searchText);
        resultGridPane.setOnHiddenColumnsChanged(this::updateHiddenColumnNames);
        resultGridPane.setDefaultSupported(!SqlDialect.SQLITE.equals(queryTab.dbEngine));

        EditableResultController editableResultController = EditableResultController.getInstance(resultGridPane);
        editableResultController.setOnReload(statusMessage -> queryTab.reload(sql, statusMessage));
        SelectSourceTableEntity selectSourceTableEntity = EditableSelectDetector.getInstance().getSourceTable(sql);
        if (selectSourceTableEntity != null) {
            String databaseName = selectSourceTableEntity.getDatabaseName();
            if (databaseName.isEmpty()) databaseName = getTrimmedString(currentDatabase);
            if (databaseName.isEmpty()) databaseName = getTrimmedString(queryTab.activeDatabaseSupplier.get());
            String editSessionKey = queryTab.sessionKey + SessionKeyEnum.SEPARATOR + SessionKeyEnum.EDIT;
            editableResultController.enableEditingFor(queryTab.connectionUuid, editSessionKey, databaseName, selectSourceTableEntity.getTableName(), columnNames);
        }

        Tab gridTab = new Tab(resultSetNumber == 1 ? __("Resultado") : __("Resultado {0}", resultSetNumber), editableResultController);
        gridTab.setGraphic(AppIcon.of(AppIconEnum.TABLE));
        queryTab.resultTabPane.getTabs().add(resultSetNumber - 1, gridTab);
    }

    /**
     * Una columna que se muestra de nuevo deja de estar oculta; las de otros resultados que no estan en esta rejilla
     * se conservan.
     */
    private void updateHiddenColumnNames(Set<String> gridHiddenColumnNames) {
        hiddenColumnNames.addAll(gridHiddenColumnNames);
        for (EditableResultController editableResultController : getEditableResultControllers()) {
            editableResultController.getResultGridPane().getTableView().getColumns().stream()
                .filter(column -> column.isVisible())
                .forEach(column -> hiddenColumnNames.remove(String.valueOf(column.getUserData())));
        }
    }
}
