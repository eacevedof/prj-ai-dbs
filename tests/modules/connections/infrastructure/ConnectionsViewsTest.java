package modules.connections.infrastructure;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.TextField;
import javafx.scene.control.TreeCell;
import javafx.scene.control.TreeItem;
import javafx.scene.control.TreeView;
import javafx.scene.input.KeyEvent;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.components.menus.MenuHeaderComponent;
import static modules.shared.domain.Primitives.getTrimmedString;

import core.boot.DesktopApplication;
import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.workspace.domain.enums.WorkspaceKeyEnum;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateDto;
import modules.workspace.application.getworkspacestate.GetWorkspaceStateService;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.application.mothers.ConnectionPrimitivesMother;
import modules.connections.infrastructure.controllers.ConnectionDialogController;
import modules.connections.infrastructure.controllers.ConnectionsPanelController;

/**
 * Carga las vistas en una Scene sin mostrar ninguna ventana: falla si un fx:id, un onAction o el initialize() del
 * controller no casan con el .fxml.
 */
final class ConnectionsViewsTest extends AbstractTestCase {

    @BeforeAll
    static void startJavaFx() {
        bootFreshDatabase("ConnectionsViewsTest");
        try {
            Platform.startup(() -> { });
        }
        catch (IllegalStateException e) {
            // ya arrancado por otra clase de test
        }
    }

    @Test
    void testMainWindowLoadsConnectionsPanelWithSavedConnections() throws Exception {
        CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(ConnectionPrimitivesMother.getValidLocal("loc-vista")));

        Parent mainWindow = loadOnFxThread("/modules/workspace/infrastructure/views/main-window.fxml");

        TreeView<?> connectionsTreeView = (TreeView<?>) mainWindow.lookup("#connectionsTreeView");
        assertTrue(connectionsTreeView.getRoot().getChildren().stream()
            .anyMatch(item -> item.getValue() instanceof Map<?, ?> value && "loc-vista".equals(getTrimmedString(value.get(ConnectionsKeyEnum.CONNECTION_NAME)))));
    }

    @Test
    void testOpenConnectionTreeHangsUnderItsConnectionAndGetsTheFilters() throws Exception {
        Map<String, Object> connection = CreateConnectionService.getInstance().invoke(
            CreateConnectionDto.fromPrimitives(ConnectionPrimitivesMother.getValidLocal("loc-arbol"))
        ).getConnection();
        String connectionUuid = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        FakeTreeHandler fakeTreeHandler = new FakeTreeHandler();

        CompletableFuture<TreeItem<?>> attachedItem = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader fxmlLoader = new FXMLLoader(DesktopApplication.class.getResource("/modules/workspace/infrastructure/views/main-window.fxml"), core.config.TranslatorResourceBundle.getInstance());
                Parent mainWindow = fxmlLoader.load();
                new Scene(mainWindow);
                mainWindow.applyCss();
                ConnectionsPanelController panel = (ConnectionsPanelController) fxmlLoader.getNamespace().get("connectionsPanelController");
                panel.attachTree(connectionUuid, fakeTreeHandler);
                ((TextField) mainWindow.lookup("#objectFilterField")).setText("cust");
                TreeView<?> connectionsTreeView = (TreeView<?>) mainWindow.lookup("#connectionsTreeView");
                TreeItem<?> connectionItem = connectionsTreeView.getRoot().getChildren().stream()
                    .filter(item -> item.getValue() instanceof Map<?, ?> value && connectionUuid.equals(getTrimmedString(value.get(ConnectionsKeyEnum.CONNECTION_UUID))))
                    .findFirst().orElseThrow();
                panel.detachTree(connectionUuid);
                // se completa despues de desconectar: el hilo del test no debe mirar los hijos antes de que se quiten
                attachedItem.complete(connectionItem);
            }
            catch (Exception e) {
                attachedItem.completeExceptionally(e);
            }
        });

        TreeItem<?> connectionItem = attachedItem.get(20, TimeUnit.SECONDS);
        // el filtro se guarda con retraso (MainWindowController): se espera a que este guardado, para que no caiga
        // sobre la BD de la siguiente clase de test mientras bootFreshDatabase la rehace
        String savedObjectFilter = waitForSavedState(WorkspaceKeyEnum.OBJECT_FILTER, "cust");
        assertEquals(List.of("db_one", "db_two"), fakeTreeHandler.childrenWhenAttached);
        assertEquals("cust", fakeTreeHandler.objectFilter);
        assertTrue(connectionItem.getChildren().isEmpty());
        assertEquals("cust", savedObjectFilter);
    }

    @Test
    void testConnectionMenuIsGroupedInBlocks() throws Exception {
        Path folder = Files.createDirectories(Path.of("target", "test-home", "ConnectionsViewsTest", "sqlite-folder").toAbsolutePath());
        Map<String, Object> sqlitePrimitives = Primitives.merge(ConnectionPrimitivesMother.getValidLocal("menu-sqlite"), Primitives.of(
            "dbEngine", DbEngineEnum.SQLITE, "host", "", "port", "", "userName", "", "databaseName", folder.toString()
        ));
        String sqliteUuid = getTrimmedString(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(sqlitePrimitives)).getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
        String mysqlUuid = getTrimmedString(CreateConnectionService.getInstance().invoke(
            CreateConnectionDto.fromPrimitives(ConnectionPrimitivesMother.getValidLocal("menu-mysql"))
        ).getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));

        CompletableFuture<Map<String, Object>> menus = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader fxmlLoader = new FXMLLoader(DesktopApplication.class.getResource("/modules/workspace/infrastructure/views/main-window.fxml"), core.config.TranslatorResourceBundle.getInstance());
                Parent mainWindow = fxmlLoader.load();
                new Scene(mainWindow);
                mainWindow.applyCss();
                ConnectionsPanelController panel = (ConnectionsPanelController) fxmlLoader.getNamespace().get("connectionsPanelController");
                TreeView<?> connectionsTreeView = (TreeView<?>) mainWindow.lookup("#connectionsTreeView");
                Map<String, Object> result = new java.util.HashMap<>();
                List<MenuItem> sqliteClosed = panel.getConnectionMenuItems(sqliteUuid);
                result.put("sqliteClosed", sqliteClosed);
                result.put("mysqlClosed", panel.getConnectionMenuItems(mysqlUuid));
                // casos 4: disparar una cabecera no cambia la fila elegida
                TreeItem<?> mysqlRow = connectionsTreeView.getRoot().getChildren().stream()
                    .filter(item -> item.getValue() instanceof Map<?, ?> value && mysqlUuid.equals(getTrimmedString(value.get(ConnectionsKeyEnum.CONNECTION_UUID))))
                    .findFirst().orElseThrow();
                connectionsTreeView.getSelectionModel().select((TreeItem) mysqlRow);
                sqliteClosed.get(0).fire();
                result.put("selectionUnchanged", connectionsTreeView.getSelectionModel().getSelectedItem() == mysqlRow);
                panel.markConnectionOpen(sqliteUuid);
                panel.attachTree(sqliteUuid, new FakeTreeHandler());
                result.put("sqliteOpen", panel.getConnectionMenuItems(sqliteUuid));
                panel.detachTree(sqliteUuid);
                menus.complete(result);
            }
            catch (Exception e) {
                menus.completeExceptionally(e);
            }
        });

        Map<String, Object> result = menus.get(20, TimeUnit.SECONDS);
        @SuppressWarnings("unchecked") List<MenuItem> sqliteClosed = (List<MenuItem>) result.get("sqliteClosed");
        @SuppressWarnings("unchecked") List<MenuItem> mysqlClosed = (List<MenuItem>) result.get("mysqlClosed");
        @SuppressWarnings("unchecked") List<MenuItem> sqliteOpen = (List<MenuItem>) result.get("sqliteOpen");

        assertEquals(List.of(
            __("Conexión"), __("Conectar"), __("Desconectar"), __("Refrescar (F5)"), "-",
            __("Clonar"), __("Renombrar..."), __("Editar..."), "-",
            __("Eliminar"), "-", __("Abrir carpeta contenedora"), "-",
            __("Bases de datos"), __("Crear BD...")
        ), getMenuTexts(sqliteClosed));
        assertEquals(List.of(
            __("Conexión"), __("Conectar"), __("Desconectar"), __("Refrescar (F5)"), "-",
            __("Clonar"), __("Renombrar..."), __("Editar..."), "-",
            __("Eliminar"), "-", __("Bases de datos"), __("Crear BD...")
        ), getMenuTexts(mysqlClosed));
        for (List<MenuItem> menuItems : List.of(sqliteClosed, mysqlClosed)) {
            for (int headerIndex : List.of(0, menuItems.size() - 2)) {
                MenuItem header = menuItems.get(headerIndex);
                assertTrue(header.isDisable());
                assertTrue(header.getOnAction() == null);
                assertTrue(header.getStyleClass().contains(MenuHeaderComponent.STYLE_CLASS));
            }
        }
        assertEquals(__("Bases de datos"), sqliteClosed.get(sqliteClosed.size() - 2).getText());
        assertTrue(getMenuItemByText(sqliteClosed, __("Refrescar (F5)")).isDisable());
        assertTrue(getMenuItemByText(sqliteClosed, __("Crear BD...")).isDisable());
        assertTrue(result.get("selectionUnchanged") == Boolean.TRUE);
        assertTrue(getMenuItemByText(sqliteOpen, __("Conectar")).isDisable());
        assertTrue(getMenuItemByText(sqliteOpen, __("Eliminar (desconéctala antes)")).isDisable());
        assertFalse(getMenuItemByText(sqliteOpen, __("Refrescar (F5)")).isDisable());
        assertEquals(__("Conexión"), sqliteOpen.get(0).getText());
    }

    private static List<String> getMenuTexts(List<MenuItem> menuItems) {
        return menuItems.stream().map(menuItem -> menuItem instanceof SeparatorMenuItem ? "-" : menuItem.getText()).toList();
    }

    private static MenuItem getMenuItemByText(List<MenuItem> menuItems, String text) {
        return menuItems.stream().filter(menuItem -> text.equals(menuItem.getText())).findFirst().orElseThrow();
    }

    private static String waitForSavedState(String stateKey, String expectedValue) throws InterruptedException {
        long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        String stateValue = "";
        while (System.nanoTime() < deadlineNanos) {
            stateValue = GetWorkspaceStateService.getInstance().invoke(GetWorkspaceStateDto.fromPrimitives(Primitives.of(
                "stateKey", stateKey
            ))).getStateValue();
            if (expectedValue.equals(stateValue)) return stateValue;
            Thread.sleep(50);
        }
        return stateValue;
    }

    @Test
    void testConnectionDialogLoads() throws Exception {
        Parent connectionDialog = loadOnFxThread("/modules/connections/infrastructure/views/connection-dialog.fxml");

        assertTrue(connectionDialog.lookup("#connectionNameField") != null);
    }

    @Test
    void testSqliteWithSshHidesTheFileButtonAndShowsItsSummary() throws Exception {
        CompletableFuture<Map<String, Boolean>> checks = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                FXMLLoader fxmlLoader = new FXMLLoader(DesktopApplication.class.getResource("/modules/connections/infrastructure/views/connection-dialog.fxml"), core.config.TranslatorResourceBundle.getInstance());
                Parent root = fxmlLoader.load();
                new Scene(root);
                root.applyCss();
                ConnectionDialogController dialog = (ConnectionDialogController) fxmlLoader.getController();
                dialog.loadConnection("", savedUuid -> { });
                @SuppressWarnings("unchecked") ComboBox<String> engineComboBox = (ComboBox<String>) root.lookup("#dbEngineComboBox");
                CheckBox sshCheckBox = (CheckBox) root.lookup("#sshEnabledCheckBox");
                Button fileButton = (Button) root.lookup("#sqliteFileButton");
                Label summaryLabel = (Label) root.lookup("#tunnelSummaryLabel");
                Map<String, Boolean> result = new java.util.LinkedHashMap<>();

                engineComboBox.setValue(DbEngineEnum.SQLITE);
                result.put("1 ssh enabled", !sshCheckBox.isDisable());
                result.put("1 button visible", fileButton.isVisible());

                sshCheckBox.setSelected(true);
                result.put("2 button hidden", !fileButton.isVisible() && !fileButton.isManaged());
                result.put("2 ssh summary", summaryLabel.getText().equals(__("SQLite por SSH: Fichero es la ruta del .sqlite en el servidor; hace falta sqlite3 allí. Solo lectura.")));

                sshCheckBox.setSelected(false);
                result.put("3 button visible", fileButton.isVisible() && fileButton.isManaged());
                result.put("3 local summary", summaryLabel.getText().equals(__("SQLite local: Fichero es la ruta del .sqlite. Si es una carpeta, al guardar se crea dentro un .sqlite vacío.")));

                sshCheckBox.setSelected(true);
                engineComboBox.setValue(DbEngineEnum.FILES);
                result.put("4 ssh off and disabled", !sshCheckBox.isSelected() && sshCheckBox.isDisable());
                result.put("4 button visible", fileButton.isVisible() && fileButton.isManaged());
                checks.complete(result);
            }
            catch (Exception e) {
                checks.completeExceptionally(e);
            }
        });

        Map<String, Boolean> result = checks.get(20, TimeUnit.SECONDS);
        List<String> failedChecks = result.entrySet().stream().filter(check -> !check.getValue()).map(Map.Entry::getKey).toList();
        assertEquals(List.of(), failedChecks);
    }

    /**
     * Un arbol de mentira: dos BD bajo la conexion y los filtros que le llegan del panel.
     */
    private static final class FakeTreeHandler implements ConnectionTreeHandler {

        private List<Object> childrenWhenAttached = List.of();
        private String objectFilter = "";

        @Override
        public void attach(TreeItem<Object> connectionItem, Runnable onViewChanged, Consumer<String> onStatusChanged) {
            connectionItem.getChildren().setAll(List.of(new TreeItem<>("db_one"), new TreeItem<>("db_two")));
            childrenWhenAttached = connectionItem.getChildren().stream().map(TreeItem::getValue).toList();
            onStatusChanged.accept("2 BD");
        }

        @Override
        public void updateCell(TreeCell<Object> treeCell, TreeItem<Object> treeItem) {
            treeCell.setText(String.valueOf(treeItem.getValue()));
        }

        @Override
        public void onSelected(TreeItem<Object> treeItem) {
        }

        @Override
        public void onActivated(TreeItem<Object> treeItem) {
        }

        @Override
        public void onKeyPressed(TreeItem<Object> treeItem, KeyEvent keyEvent) {
        }

        @Override
        public void refresh(TreeItem<Object> treeItem) {
        }

        @Override
        public void setFilters(String databaseFilter, String objectFilter) {
            this.objectFilter = objectFilter;
        }
    }

    private Parent loadOnFxThread(String fxmlPath) throws Exception {
        CompletableFuture<Parent> loadedRoot = new CompletableFuture<>();
        Platform.runLater(() -> {
            try {
                Parent root = new FXMLLoader(DesktopApplication.class.getResource(fxmlPath), core.config.TranslatorResourceBundle.getInstance()).load();
                new Scene(root).getStylesheets().add(DesktopApplication.class.getResource(DesktopApplication.PATH_STYLES).toExternalForm());
                root.applyCss();
                loadedRoot.complete(root);
            }
            catch (Exception e) {
                loadedRoot.completeExceptionally(e);
            }
        });
        return loadedRoot.get(20, TimeUnit.SECONDS);
    }
}
