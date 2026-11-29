package modules.workspace.infrastructure.controllers;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.control.Tab;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.icons.AppIconEnum;
import modules.shared.infrastructure.components.icons.AppIcon;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.views.SqlCodeArea;
import modules.shared.infrastructure.controllers.AbstractFxController;

import core.config.TranslatorResourceBundle;
import static core.config.Global.__;

import modules.explorer.application.gettableinfo.GetTableInfoDto;
import modules.explorer.application.gettableinfo.GetTableInfoService;
import modules.explorer.infrastructure.views.TableInfoFormatter;

import modules.query.infrastructure.controllers.QueryTabController;
import modules.query.infrastructure.controllers.TableDataTabController;

/**
 * Las pestañas de la conexion (ConnectionTabController): las de query (cada una con su sesion), Info y Datos de una
 * tabla, renombrar y cerrar (siempre queda una de query). Su menu contextual: ConnectionTabMenus.
 */
final class ConnectionQueryTabsController extends AbstractFxController {

    private static final String PATH_QUERY_TAB = "/modules/query/infrastructure/views/query-tab.fxml";
    private static final String PATH_TABLE_DATA_TAB = "/modules/query/infrastructure/views/table-data-tab.fxml";

    private final ConnectionTabController connectionTab;

    ConnectionQueryTabsController(ConnectionTabController connectionTab) {
        this.connectionTab = connectionTab;
    }

    /**
     * Feature 10: la pestaña Info de una tabla o vista (DDL, indices y tamaño, con el resaltado SQL), leida en segundo
     * plano con la sesion del arbol.
     */
    void showTableInfo(String databaseName, String tableName) {
        SqlCodeArea infoViewer = SqlCodeArea.getViewerInstance();
        infoViewer.setWrapText(false);
        infoViewer.setSql(__("Cargando..."));
        Tab infoTab = new Tab(__("Info: {0}", tableName), infoViewer.getScrollPane());
        infoTab.setGraphic(AppIcon.of(AppIconEnum.INFO));
        infoTab.setTooltip(new Tooltip(databaseName + "." + tableName));
        connectionTab.queryTabPane.getTabs().add(infoTab);
        connectionTab.queryTabPane.getSelectionModel().select(infoTab);

        GetTableInfoDto getTableInfoDto = GetTableInfoDto.fromPrimitives(Primitives.of(
            "connectionUuid", connectionTab.connectionUuid,
            "sessionKey", connectionTab.getExplorerSessionKey(),
            "databaseName", databaseName,
            "tableName", tableName
        ));
        Task<String> tableInfoTask = new Task<>() {
            @Override
            protected String call() throws SQLException {
                return TableInfoFormatter.getInstance().getText(GetTableInfoService.getInstance().invoke(getTableInfoDto));
            }
        };
        tableInfoTask.setOnSucceeded(event -> infoViewer.setSql(tableInfoTask.getValue()));
        tableInfoTask.setOnFailed(event -> infoViewer.setSql(getErrorMessage(tableInfoTask.getException())));
        startDaemon(tableInfoTask, "table-info");
    }

    /**
     * Feature 7: la pestaña Datos de una tabla; si ya esta abierta, se va a ella (con su filtro intacto).
     */
    void showTableData(String databaseName, String tableName) {
        for (Tab tab : connectionTab.queryTabPane.getTabs()) {
            if (tab.getUserData() instanceof TableDataTabController tableDataTabController && tableDataTabController.isTable(databaseName, tableName)) {
                connectionTab.queryTabPane.getSelectionModel().select(tab);
                return;
            }
        }

        FXMLLoader fxmlLoader = new FXMLLoader(ConnectionTabController.class.getResource(PATH_TABLE_DATA_TAB), TranslatorResourceBundle.getInstance());
        Parent tableDataRoot;
        try {
            tableDataRoot = fxmlLoader.load();
        }
        catch (IOException e) {
            showAndLogError(e);
            return;
        }
        connectionTab.queryTabCounter++;
        TableDataTabController tableDataTabController = fxmlLoader.getController();
        tableDataTabController.setup(
            connectionTab.connectionUuid,
            connectionTab.connectionTabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.DATA_PREFIX + connectionTab.queryTabCounter,
            databaseName,
            tableName
        );

        Tab tableDataTab = new Tab(__("Datos: {0}", tableName), tableDataRoot);
        tableDataTab.setGraphic(AppIcon.of(AppIconEnum.TABLE));
        tableDataTab.setTooltip(new Tooltip(databaseName + "." + tableName));
        tableDataTab.setUserData(tableDataTabController);
        tableDataTab.setOnCloseRequest(event -> {
            if (tableDataTabController.hasPendingChanges() && !isConfirmed(__("La pestaña tiene cambios sin guardar. ¿Cerrarla y perderlos?"))) {
                event.consume();
            }
        });
        tableDataTab.setOnClosed(event -> connectionTab.closeSessionsInBackground(tableDataTabController.getSessionKey()));
        tableDataTab.setContextMenu(connectionTab.tabMenus.getTabContextMenu(tableDataTab));
        connectionTab.queryTabPane.getTabs().add(tableDataTab);
        connectionTab.queryTabPane.getSelectionModel().select(tableDataTab);
        tableDataTabController.onRefresh();
    }

    QueryTabController addQueryTab() {
        return addQueryTab("", "");
    }

    /**
     * Una pestaña de query; title vacio = "Query N". Las recuperadas llegan con su titulo y su SQL. null si su vista no
     * carga (ya se ha ensenado el error y queda en errors.log).
     */
    QueryTabController addQueryTab(String title, String sql) {
        FXMLLoader fxmlLoader = new FXMLLoader(ConnectionTabController.class.getResource(PATH_QUERY_TAB), TranslatorResourceBundle.getInstance());
        Parent queryTabRoot;
        try {
            queryTabRoot = fxmlLoader.load();
        }
        catch (IOException e) {
            showAndLogError(e);
            return null;
        }

        connectionTab.queryTabCounter++;
        String queryTabKey = connectionTab.connectionTabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.QUERY_PREFIX + connectionTab.queryTabCounter;
        Tab queryTab = new Tab();
        Label queryTabLabel = new Label(title.isEmpty() ? __("Query {0}", connectionTab.queryTabCounter) : title);
        queryTabLabel.setMnemonicParsing(false);
        queryTabLabel.setGraphic(AppIcon.of(AppIconEnum.QUERY));
        queryTabLabel.setOnMouseClicked(mouseEvent -> {
            if (mouseEvent.getButton() == MouseButton.PRIMARY && mouseEvent.getClickCount() == 2) {
                renameQueryTab(queryTabLabel);
            }
        });
        queryTab.setGraphic(queryTabLabel);
        queryTab.setContent(queryTabRoot);

        QueryTabController queryTabController = fxmlLoader.getController();
        queryTabController.setup(
            connectionTab.connectionUuid,
            queryTabKey,
            connectionTab::getActiveDatabase,
            connectionTab::setActiveDatabase,
            this::addQueryTab,
            () -> closeQueryTab(queryTab)
        );
        queryTabController.setSchemaCache(connectionTab.schemaCache);
        if (!sql.isEmpty()) queryTabController.setSql(sql);
        queryTabController.setOnSqlChanged(connectionTab::scheduleSaveState);
        queryTab.setUserData(queryTabController);
        queryTab.setOnCloseRequest(event -> {
            if (queryTabController.hasPendingChanges() && !isConfirmed(__("La pestaña tiene cambios sin guardar. ¿Cerrarla y perderlos?"))) {
                event.consume();
            }
        });
        queryTab.setOnClosed(event -> onQueryTabClosed(queryTabController));
        queryTab.setContextMenu(connectionTab.tabMenus.getQueryTabContextMenu(queryTab, () -> renameQueryTab(queryTabLabel)));

        connectionTab.queryTabPane.getTabs().add(queryTab);
        connectionTab.queryTabPane.getSelectionModel().select(queryTab);
        Platform.runLater(queryTabController::focusEditor);
        return queryTabController;
    }

    /**
     * Ctrl+W: quitar la pestaña desde codigo no lanza onClosed, por eso se llama a mano.
     */
    private void closeQueryTab(Tab queryTab) {
        connectionTab.tabMenus.closeTabs(List.of(queryTab));
    }

    /**
     * Siempre queda al menos una pestaña de query, como en SQLyog.
     */
    private void onQueryTabClosed(QueryTabController queryTabController) {
        queryTabController.cancel();
        connectionTab.closeSessionsInBackground(queryTabController.getSessionKey());
        if (getQueryTabControllers().isEmpty()) {
            addQueryTab();
        }
    }

    private void renameQueryTab(Label queryTabLabel) {
        TextInputDialog textInputDialog = new TextInputDialog(queryTabLabel.getText());
        ThemeComponent.getInstance().applyTo(textInputDialog);
        textInputDialog.setTitle(__("Renombrar pestaña"));
        textInputDialog.setHeaderText(null);
        textInputDialog.setContentText(__("Nombre:"));
        textInputDialog.showAndWait()
            .map(String::trim)
            .filter(newName -> !newName.isEmpty())
            .ifPresent(newName -> {
                queryTabLabel.setText(newName);
                connectionTab.scheduleSaveState();
            });
    }

    void insertTextInSelectedQueryTab(String text) {
        QueryTabController selectedQueryTabController = getSelectedQueryTabController();
        if (selectedQueryTabController != null) {
            selectedQueryTabController.insertText(text);
        }
    }

    /**
     * Desde el arbol: el SQL en una pestaña nueva, para no pisar lo que se esta escribiendo.
     */
    void executeInNewQueryTab(String sql) {
        QueryTabController queryTabController = addQueryTab();
        if (queryTabController != null) queryTabController.setSqlAndExecute(sql);
    }

    private QueryTabController getSelectedQueryTabController() {
        Tab selectedTab = connectionTab.queryTabPane.getSelectionModel().getSelectedItem();
        return selectedTab != null && selectedTab.getUserData() instanceof QueryTabController queryTabController ? queryTabController : null;
    }

    List<QueryTabController> getQueryTabControllers() {
        List<QueryTabController> queryTabControllers = new ArrayList<>();
        for (Tab queryTab : connectionTab.queryTabPane.getTabs()) {
            if (queryTab.getUserData() instanceof QueryTabController queryTabController) {
                queryTabControllers.add(queryTabController);
            }
        }
        return queryTabControllers;
    }
}
