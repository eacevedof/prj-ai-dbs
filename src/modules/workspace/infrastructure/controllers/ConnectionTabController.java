package modules.workspace.infrastructure.controllers;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

import javafx.animation.PauseTransition;
import javafx.collections.ListChangeListener;
import javafx.fxml.FXML;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.util.Duration;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SystemDatabaseDetector;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.components.combobox.FilterableComboBoxComponent;
import modules.shared.infrastructure.components.uuid.UuidGenerator;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.infrastructure.controllers.ConnectionViewController;
import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import core.boot.ErrorLogComponent;
import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.explorer.infrastructure.controllers.ExplorerTreeController;

import modules.query.infrastructure.controllers.QueryTabController;
import modules.query.infrastructure.controllers.SchemaCacheController;

import modules.workspace.domain.enums.WorkspaceConfigEnum;
import modules.workspace.domain.enums.WorkspaceKeyEnum;
import modules.workspace.domain.enums.WorkspaceMessageEnum;
import modules.workspace.application.getquerytabs.GetQueryTabsDto;
import modules.workspace.application.getquerytabs.GetQueryTabsResultDto;
import modules.workspace.application.savequerytabs.SaveQueryTabsDto;
import modules.workspace.application.getquerytabs.GetQueryTabsService;
import modules.workspace.application.savequerytabs.SaveQueryTabsService;

/**
 * Una conexion abierta: sus pestañas de query (el arbol de objetos va bajo la conexion en el panel de la izquierda). Tiene una BD activa comun (la que se elige en el
 * arbol o con un USE) que se aplica a cada ejecucion. Cada pestaña de query lleva su propia sesion MySQL, asi una
 * query larga no bloquea ni el arbol ni las otras pestañas. Al cerrar, se cancela lo que corra y se cierran sus sesiones.
 * <p>
 * Su estado es de paquete: lo leen sus partes, ConnectionQueryTabsController (pestañas), ConnectionTabMenus (su menu),
 * ConnectionDialogsController (dialogos sobre una BD) y ConnectionFilesBarController (motor "Ficheros").
 */
public final class ConnectionTabController extends AbstractFxController implements ConnectionViewController {

    private static final String CONNECTION_TAB_PREFIX = "ctab-";
    private static final String STYLE_SYSTEM_DATABASE = "active-database-system";
    private static final String STYLE_SYSTEM_DATABASE_ITEM = "explorer-db-system";
    // las pestañas se guardan un poco despues del ultimo cambio, no a cada tecla
    private static final double SAVE_STATE_DELAY_MS = 1500;

    // lo leen las partes de la pestaña (mismo paquete)
    final ExplorerTreeController explorerTreeController = ExplorerTreeController.getInstance();
    @FXML
    TabPane queryTabPane;
    @FXML
    Label filesStatusLabel;
    @FXML
    Button saveFilesButton;
    String connectionUuid = "";
    String connectionTabUuid = "";
    Supplier<Set<String>> openConnectionUuidsSupplier = Set::of;
    String activeDatabase = "";
    int queryTabCounter;
    SchemaCacheController schemaCache;
    final ConnectionQueryTabsController queryTabs = new ConnectionQueryTabsController(this);
    final ConnectionTabMenus tabMenus = new ConnectionTabMenus(this);
    private final ConnectionDialogsController dialogs = new ConnectionDialogsController(this);
    private final ConnectionFilesBarController filesBar = new ConnectionFilesBarController(this);

    @FXML
    private ComboBox<String> activeDatabaseComboBox;
    @FXML
    private Label systemDatabaseWarningLabel;
    @FXML
    private Button exportSqlDumpButton;
    @FXML
    private Button reloadFilesButton;

    private SystemDatabaseDetector systemDatabaseDetector = SystemDatabaseDetector.getInstance("");
    private FilterableComboBoxComponent activeDatabaseFilterComponent;
    private final PauseTransition saveStateDelay = new PauseTransition(Duration.millis(SAVE_STATE_DELAY_MS));
    private boolean isRestoring;

    /**
     * Lo llama la ventana principal al abrir la conexion: pinta el arbol y deja una pestaña de query vacia.
     */
    @Override
    public void setup(Map<String, Object> connection) {
        connectionUuid = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        connectionTabUuid = UuidGenerator.getInstance().getUniqueIdWithPrefix(CONNECTION_TAB_PREFIX);
        activeDatabaseFilterComponent = FilterableComboBoxComponent.getInstance(activeDatabaseComboBox);
        activeDatabaseFilterComponent.setOnChosen(this::setActiveDatabase);
        String dbEngine = getTrimmedString(connection.get(ConnectionsKeyEnum.DB_ENGINE));
        systemDatabaseDetector = SystemDatabaseDetector.getInstance(dbEngine);
        activeDatabaseComboBox.setCellFactory(listView -> new DatabaseNameCell());
        SqlDialect sqlDialect = SqlDialect.getInstance(dbEngine);
        setActiveDatabase(sqlDialect.getInitialDatabase(getTrimmedString(connection.get(ConnectionsKeyEnum.DATABASE_NAME))));
        schemaCache = SchemaCacheController.getInstance(connectionUuid, connectionTabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.COMPLETION);

        explorerTreeController.setup(
            connectionUuid,
            getExplorerSessionKey(),
            this::getActiveDatabase,
            this::setActiveDatabase,
            queryTabs::insertTextInSelectedQueryTab,
            queryTabs::executeInNewQueryTab
        );
        explorerTreeController.setFilesConnection(DbEngineEnum.FILES.equals(dbEngine));
        explorerTreeController.setOnShowTableInfo(queryTabs::showTableInfo);
        explorerTreeController.setOnShowTableData(queryTabs::showTableData);
        explorerTreeController.setOnRefreshed(() -> schemaCache.clear());
        explorerTreeController.setOnCopyToOtherDatabase(dialogs::openCopyDialog);
        explorerTreeController.setOnExportSqlDump(dialogs::openSqlDumpDialog);
        explorerTreeController.setOnExecuteSqlFile(dialogs::openExecuteSqlFileDialog);
        explorerTreeController.setOnRenameDatabase(dialogs::openRenameDatabaseDialog);
        explorerTreeController.setOnDuplicateDatabase(dialogs::openDuplicateDatabaseDialog);
        explorerTreeController.setOnDatabasesLoaded(this::setDatabaseNames);
        activeDatabaseComboBox.setPromptText(__("(ninguna)"));
        boolean isSqlDumpSupported = sqlDialect.isSqlDumpSupported();
        exportSqlDumpButton.setVisible(isSqlDumpSupported);
        exportSqlDumpButton.setManaged(isSqlDumpSupported);
        boolean isFiles = DbEngineEnum.FILES.equals(dbEngine);
        for (Node filesControl : List.of(filesStatusLabel, saveFilesButton, reloadFilesButton)) {
            filesControl.setVisible(isFiles);
            filesControl.setManaged(isFiles);
        }
        if (isFiles) filesBar.syncFilesFolder(false);
        restoreQueryTabs();
        saveStateDelay.setOnFinished(event -> saveState());
        queryTabPane.getTabs().addListener((ListChangeListener<Tab>) change -> scheduleSaveState());
        queryTabPane.getSelectionModel().selectedItemProperty().addListener((observable, oldTab, newTab) -> scheduleSaveState());
    }

    /**
     * "Guardar en ficheros": solo se reescriben los ficheros cuya tabla cambio.
     */
    @FXML
    private void onSaveFiles() {
        filesBar.saveFiles();
    }

    /**
     * Se pregunta antes: lo editado y no guardado se pierde.
     */
    @FXML
    private void onReloadFiles() {
        filesBar.reloadFiles();
    }

    public String getActiveDatabase() {
        return activeDatabase;
    }

    /**
     * Las conexiones abiertas en la ventana (destinos de la copia).
     */
    public void setOpenConnectionUuidsSupplier(Supplier<Set<String>> openConnectionUuidsSupplier) {
        this.openConnectionUuidsSupplier = openConnectionUuidsSupplier;
    }

    @FXML
    private void onExportSqlDump() {
        dialogs.openSqlDumpDialog(activeDatabase);
    }

    @FXML
    private void onExecuteSqlFile() {
        dialogs.openExecuteSqlFileDialog(activeDatabase);
    }

    String getExplorerSessionKey() {
        return connectionTabUuid + SessionKeyEnum.SEPARATOR + SessionKeyEnum.EXPLORER;
    }

    /**
     * El arbol va bajo la conexion en el panel de la izquierda; la ventana lo engancha y empieza a cargarse.
     */
    @Override
    public ConnectionTreeHandler getConnectionTreeHandler() {
        return explorerTreeController;
    }

    /**
     * Las pestañas de query (titulo, SQL y cual esta delante) y la BD activa, para abrir la conexion como se dejo. Las
     * de Datos e Info no se guardan: se vuelven a abrir desde el arbol.
     */
    @Override
    public void saveState() {
        saveStateDelay.stop();
        if (isRestoring || connectionUuid.isEmpty()) return;
        Tab selectedTab = queryTabPane.getSelectionModel().getSelectedItem();
        List<Map<String, Object>> queryTabs = new ArrayList<>();
        for (Tab tab : queryTabPane.getTabs()) {
            if (!(tab.getUserData() instanceof QueryTabController queryTabController)) continue;
            queryTabs.add(Primitives.of(
                WorkspaceKeyEnum.TAB_TITLE, getQueryTabTitle(tab, queryTabs.size() + 1),
                WorkspaceKeyEnum.SQL_TEXT, queryTabController.getSql(),
                WorkspaceKeyEnum.IS_SELECTED, tab == selectedTab
            ));
        }
        try {
            SaveQueryTabsService.getInstance().invoke(SaveQueryTabsDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid,
                "activeDatabase", activeDatabase,
                "queryTabs", queryTabs
            )));
        }
        catch (RuntimeException e) {
            // se guarda solo, sin que nadie lo pida: un fallo no debe sacar un dialogo a cada tecla
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_SAVE_QUERY_TABS_X, getErrorMessage(e)));
        }
    }

    @Override
    public void close() {
        saveState();
        explorerTreeController.detach();
        for (QueryTabController queryTabController : queryTabs.getQueryTabControllers()) {
            queryTabController.cancel();
        }
        closeSessionsInBackground(connectionTabUuid);
    }

    /**
     * Las BD que lee el arbol de la conexion (al abrirla y al refrescar): las del desplegable de la BD activa.
     */
    private void setDatabaseNames(List<String> databaseNames) {
        activeDatabaseFilterComponent.setItems(databaseNames);
        showActiveDatabaseInComboBox();
    }

    /**
     * El desplegable ensena la BD activa aunque no este en la lista (un USE a una BD que el arbol aun no conoce).
     */
    private void showActiveDatabaseInComboBox() {
        activeDatabaseFilterComponent.showValue(activeDatabase.isEmpty() ? null : activeDatabase);
    }

    void setActiveDatabase(String databaseName) {
        if (databaseName == null || databaseName.equals(activeDatabase)) return;
        activeDatabase = databaseName;
        showActiveDatabaseInComboBox();
        showSystemDatabaseWarning();
        explorerTreeController.refreshActiveDatabase();
        scheduleSaveState();
    }

    /**
     * Una BD de sistema como activa (mysql, information_schema, master...): selector en naranja y aviso al lado.
     */
    private void showSystemDatabaseWarning() {
        boolean isSystemDatabase = systemDatabaseDetector.isSystemDatabase(activeDatabase);
        systemDatabaseWarningLabel.setVisible(isSystemDatabase);
        systemDatabaseWarningLabel.setManaged(isSystemDatabase);
        activeDatabaseComboBox.getStyleClass().remove(STYLE_SYSTEM_DATABASE);
        if (isSystemDatabase) activeDatabaseComboBox.getStyleClass().add(STYLE_SYSTEM_DATABASE);
    }

    /**
     * Abre la conexion como se dejo: sus pestañas de query con su SQL, la que estaba delante y su BD activa. Sin nada
     * guardado (o si falla la lectura), una pestaña vacia como siempre.
     */
    private void restoreQueryTabs() {
        GetQueryTabsResultDto savedQueryTabs;
        try {
            savedQueryTabs = GetQueryTabsService.getInstance().invoke(GetQueryTabsDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid
            )));
        }
        catch (RuntimeException e) {
            ErrorLogComponent.getInstance().logError(__(WorkspaceMessageEnum.COULD_NOT_READ_QUERY_TABS_X, getErrorMessage(e)));
            queryTabs.addQueryTab();
            return;
        }
        if (!savedQueryTabs.getActiveDatabase().isEmpty()) setActiveDatabase(savedQueryTabs.getActiveDatabase());
        if (savedQueryTabs.getQueryTabs().isEmpty()) {
            queryTabs.addQueryTab();
            return;
        }

        isRestoring = true;
        Tab selectedTab = null;
        for (Map<String, Object> savedQueryTab : savedQueryTabs.getQueryTabs()) {
            Object sqlText = savedQueryTab.get(WorkspaceKeyEnum.SQL_TEXT);
            // si la vista no carga, un solo dialogo de error y no uno por pestaña
            if (queryTabs.addQueryTab(getTrimmedString(savedQueryTab.get(WorkspaceKeyEnum.TAB_TITLE)), sqlText == null ? "" : String.valueOf(sqlText)) == null) break;
            if (getBool(savedQueryTab.get(WorkspaceKeyEnum.IS_SELECTED))) selectedTab = queryTabPane.getTabs().getLast();
        }
        if (selectedTab != null) queryTabPane.getSelectionModel().select(selectedTab);
        isRestoring = false;
    }

    void scheduleSaveState() {
        if (isRestoring || connectionUuid.isEmpty()) return;
        saveStateDelay.playFromStart();
    }

    /**
     * El titulo de la pestaña; sin titulo, "Query N" con N su posicion entre las de query (las de Datos e Info no cuentan).
     */
    private String getQueryTabTitle(Tab queryTab, int queryTabPosition) {
        String title = queryTab.getGraphic() instanceof Label queryTabLabel ? queryTabLabel.getText().trim() : "";
        if (title.isEmpty()) return __("Query {0}", queryTabPosition);
        return title.length() > WorkspaceConfigEnum.MAX_TAB_TITLE_LENGTH ? title.substring(0, WorkspaceConfigEnum.MAX_TAB_TITLE_LENGTH) : title;
    }

    void closeSessionsInBackground(String sessionKeyPrefix) {
        startDaemon(() -> TargetSessionFactory.getInstance().closeSessions(sessionKeyPrefix), "close-sessions");
    }

    /**
     * En el desplegable de la BD activa, las de sistema en gris (como en el arbol).
     */
    private final class DatabaseNameCell extends ListCell<String> {

        @Override
        protected void updateItem(String databaseName, boolean isEmpty) {
            super.updateItem(databaseName, isEmpty);
            getStyleClass().remove(STYLE_SYSTEM_DATABASE_ITEM);
            setText(isEmpty || databaseName == null ? null : databaseName);
            if (!isEmpty && systemDatabaseDetector.isSystemDatabase(databaseName)) getStyleClass().add(STYLE_SYSTEM_DATABASE_ITEM);
        }
    }
}
