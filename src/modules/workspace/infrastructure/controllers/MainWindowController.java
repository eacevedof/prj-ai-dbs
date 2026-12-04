package modules.workspace.infrastructure.controllers;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.stage.WindowEvent;

import modules.shared.domain.enums.LanguageEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.ConnectionTreeHandler;
import modules.shared.infrastructure.components.appversion.AppVersionComponent;
import modules.shared.infrastructure.components.icons.FlagIcon;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.controllers.AbstractFxController;
import modules.shared.infrastructure.controllers.ConnectionViewController;
import static modules.shared.domain.Primitives.getTrimmedString;

import core.boot.ErrorLogComponent;
import core.boot.DesktopApplication;
import core.config.Translator;
import core.config.TranslatorResourceBundle;
import static core.config.Global.__;

import modules.settings.domain.enums.SettingsKeyEnum;
import modules.settings.application.getsetting.GetSettingDto;
import modules.settings.application.savesetting.SaveSettingDto;
import modules.settings.application.getsetting.GetSettingService;
import modules.settings.application.savesetting.SaveSettingService;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.infrastructure.factories.MongoSessionFactory;
import modules.connections.infrastructure.factories.RedisSessionFactory;
import modules.connections.infrastructure.factories.TargetSessionFactory;
import modules.connections.infrastructure.controllers.ConnectionsPanelController;

import modules.aichat.infrastructure.controllers.AiChatWindowController;
import modules.aichat.infrastructure.controllers.AiConfigDialogController;

import modules.workspace.application.resetworkspace.ResetWorkspaceDto;
import modules.workspace.application.resetworkspace.ResetWorkspaceService;

/**
 * La ventana: el panel de conexiones y una pestaña por conexion abierta, con el color de la conexion en la cabecera
 * (feature 2: produccion en rojo, preproduccion en amarillo...) y la marca PROD.
 */
public final class MainWindowController extends AbstractFxController {

    private static final String PATH_CONNECTION_TAB = "/modules/workspace/infrastructure/views/connection-tab.fxml";
    private static final String PATH_REDIS_TAB = "/modules/redis/infrastructure/views/redis-tab.fxml";
    private static final String PATH_MONGO_TAB = "/modules/mongo/infrastructure/views/mongo-tab.fxml";
    private static final String PATH_MAIN_WINDOW = "/modules/workspace/infrastructure/views/main-window.fxml";

    @FXML
    private SplitPane mainSplitPane;
    @FXML
    private ConnectionsPanelController connectionsPanelController;
    @FXML
    private TabPane connectionTabPane;
    @FXML
    private Label noConnectionLabel;
    @FXML
    private CheckMenuItem darkThemeMenuItem;
    @FXML
    private CheckMenuItem copyOnSelectMenuItem;
    @FXML
    private MenuButton languageMenuButton;
    @FXML
    private Label versionLabel;

    private final Map<String, Tab> connectionTabsByUuid = new HashMap<>();
    private final Map<String, Runnable> connectionReleasersByUuid = new HashMap<>();
    private final Map<String, ConnectionViewController> connectionControllersByUuid = new HashMap<>();
    private final ConnectionTabHeaderView connectionTabHeaderView = new ConnectionTabHeaderView();
    private WorkspaceFiltersController workspaceFiltersController;

    @FXML
    private void initialize() {
        connectionsPanelController.setOnOpenConnection(this::openConnectionTab);
        connectionsPanelController.setOnDisconnectConnection(this::disconnect);
        workspaceFiltersController = new WorkspaceFiltersController(connectionsPanelController);
        workspaceFiltersController.install();
        // al cerrar la ventana con su X: se guarda lo de cada conexion abierta (Salir del menu lo hace en onExit)
        connectionTabPane.sceneProperty().addListener((sceneObservable, oldScene, newScene) -> {
            if (newScene == null) return;
            // al cambiar de idioma la escena es la misma (ya tiene ventana): se engancha directamente
            if (newScene.getWindow() != null) newScene.getWindow().addEventHandler(WindowEvent.WINDOW_CLOSE_REQUEST, event -> saveWorkspace());
            newScene.windowProperty().addListener((windowObservable, oldWindow, newWindow) -> {
                if (newWindow != null) newWindow.addEventHandler(WindowEvent.WINDOW_CLOSE_REQUEST, event -> saveWorkspace());
            });
        });
        connectionsPanelController.setOnConnectionFocused(connectionUuid -> {
            Tab connectionTab = connectionTabsByUuid.get(connectionUuid);
            if (connectionTab != null) connectionTabPane.getSelectionModel().select(connectionTab);
        });
        new ConnectionsPanelWidthController(mainSplitPane, connectionsPanelController).install();
        noConnectionLabel.visibleProperty().bind(Bindings.isEmpty(connectionTabPane.getTabs()));
        noConnectionLabel.setMouseTransparent(true);
        loadVersionLabel();
        darkThemeMenuItem.setSelected(ThemeComponent.getInstance().isDark());
        loadCopyOnSelectMenuItem();
        loadLanguageMenu();
    }

    /**
     * La version en el pie: asi se sabe que hay desplegado. Si no se puede leer, el pie se queda vacio y queda en
     * errors.log; la app sigue.
     */
    private void loadVersionLabel() {
        try {
            versionLabel.setText(DesktopApplication.APP_TITLE + " " + AppVersionComponent.getInstance().getVersion());
        }
        catch (IOException e) {
            ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), e);
        }
    }

    /**
     * Selector de idioma arriba a la derecha: la bandera del actual y, al abrirlo, los cuatro con su nombre en su lengua.
     */
    private void loadLanguageMenu() {
        String currentLanguage = Translator.getInstance().getLanguage();
        languageMenuButton.setGraphic(FlagIcon.getInstance().getFlag(currentLanguage));
        languageMenuButton.setText(LanguageEnum.NATIVE_NAMES.get(currentLanguage));
        for (String language : LanguageEnum.VALUES) {
            MenuItem languageMenuItem = new MenuItem(LanguageEnum.NATIVE_NAMES.get(language), FlagIcon.getInstance().getFlag(language));
            languageMenuItem.setOnAction(actionEvent -> changeLanguage(language));
            languageMenuButton.getItems().add(languageMenuItem);
        }
    }

    /**
     * Guarda el idioma y vuelve a montar la ventana en el nuevo (las pestañas abiertas se cierran: se avisa antes).
     */
    private void changeLanguage(String language) {
        if (language.equals(Translator.getInstance().getLanguage())) return;
        if (!connectionTabPane.getTabs().isEmpty()) {
            Alert alert = new Alert(Alert.AlertType.CONFIRMATION, __("Cambiar el idioma cierra las conexiones abiertas. ¿Seguir?"), ButtonType.OK, ButtonType.CANCEL);
            alert.initOwner(languageMenuButton.getScene().getWindow());
            ThemeComponent.getInstance().applyTo(alert);
            if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        }
        try {
            SaveSettingService.getInstance().invoke(SaveSettingDto.fromPrimitives(Primitives.of(
                "settingKey", SettingsKeyEnum.LANGUAGE,
                "settingValue", language
            )));
        }
        catch (RuntimeException e) {
            showError(e);
            return;
        }
        Translator.getInstance().setLanguage(language);
        closeAllConnectionTabs();
        Parent mainWindowRoot;
        try {
            mainWindowRoot = new FXMLLoader(MainWindowController.class.getResource(PATH_MAIN_WINDOW), TranslatorResourceBundle.getInstance()).load();
        }
        catch (IOException | RuntimeException e) {
            showError(e);
            return;
        }
        languageMenuButton.getScene().setRoot(mainWindowRoot);
    }

    /**
     * Cambiar de idioma y restablecer el espacio de trabajo: cierra cada pestaña como su X (guarda sus pestañas de
     * query) y luego todas las sesiones. Un fallo al cerrar una no corta el resto (queda en errors.log). Las sesiones se
     * cierran en segundo plano: con un servidor remoto o un tunel SSH, cerrar puede tardar y congelaria la ventana.
     */
    private void closeAllConnectionTabs() {
        for (Tab connectionTab : java.util.List.copyOf(connectionTabPane.getTabs())) {
            connectionTabPane.getTabs().remove(connectionTab);
            try {
                if (connectionTab.getOnClosed() != null) connectionTab.getOnClosed().handle(null);
            }
            catch (RuntimeException e) {
                ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), e);
            }
        }
        startDaemon(() -> {
            TargetSessionFactory.getInstance().closeAll();
            RedisSessionFactory.getInstance().closeAll();
            MongoSessionFactory.getInstance().closeAll();
        }, "close-all-sessions");
    }

    /**
     * Feature 37: cambia el tema de todas las ventanas abiertas y lo guarda para el siguiente arranque.
     */
    @FXML
    private void onToggleDarkTheme() {
        boolean isDark = darkThemeMenuItem.isSelected();
        try {
            SaveSettingService.getInstance().invoke(SaveSettingDto.fromPrimitives(Primitives.of(
                "settingKey", SettingsKeyEnum.THEME,
                "settingValue", isDark ? SettingsKeyEnum.THEME_DARK : SettingsKeyEnum.THEME_LIGHT
            )));
        }
        catch (RuntimeException e) {
            showError(e);
        }
        ThemeComponent themeComponent = ThemeComponent.getInstance();
        themeComponent.setDark(isDark);
        themeComponent.applyToAllWindows();
    }

    /**
     * Ver > Copiar al seleccionar con el ratón: marcado segun el ajuste guardado (activado si no se ha tocado). Si no se
     * puede leer, se queda marcado y el fallo va a errors.log.
     */
    private void loadCopyOnSelectMenuItem() {
        try {
            String copyOnSelect = GetSettingService.getInstance().invoke(GetSettingDto.fromPrimitives(Primitives.of(
                "settingKey", SettingsKeyEnum.COPY_ON_SELECT
            ))).getSettingValue();
            copyOnSelectMenuItem.setSelected(SettingsKeyEnum.COPY_ON_SELECT_ON.equals(copyOnSelect));
        }
        catch (RuntimeException e) {
            copyOnSelectMenuItem.setSelected(true);
            ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), e);
        }
    }

    /**
     * El editor de queries lee el ajuste al soltar el raton: vale ya para las pestañas abiertas.
     */
    @FXML
    private void onToggleCopyOnSelect() {
        boolean isOn = copyOnSelectMenuItem.isSelected();
        try {
            SaveSettingService.getInstance().invoke(SaveSettingDto.fromPrimitives(Primitives.of(
                "settingKey", SettingsKeyEnum.COPY_ON_SELECT,
                "settingValue", isOn ? SettingsKeyEnum.COPY_ON_SELECT_ON : SettingsKeyEnum.COPY_ON_SELECT_OFF
            )));
        }
        catch (RuntimeException e) {
            copyOnSelectMenuItem.setSelected(!isOn);
            showError(e);
        }
    }

    /**
     * Al salir de la app: los filtros que esten por guardar y las pestañas de cada conexion abierta.
     */
    private void saveWorkspace() {
        workspaceFiltersController.saveIfPending();
        for (ConnectionViewController connectionViewController : connectionControllersByUuid.values()) {
            connectionViewController.saveState();
        }
    }

    /**
     * "Desconectar" del panel: quita la pestaña de la conexion y cierra sus sesiones y su arbol, como su X.
     */
    private void disconnect(String connectionUuid) {
        Tab connectionTab = connectionTabsByUuid.get(connectionUuid);
        Runnable releaseConnection = connectionReleasersByUuid.get(connectionUuid);
        if (connectionTab == null || releaseConnection == null) return;
        connectionTabPane.getTabs().remove(connectionTab);
        releaseConnection.run();
    }

    /**
     * Menu IA > Configurar IA: el dialogo de la URL base, la key, el modelo y las filas.
     */
    @FXML
    private void onOpenAiConfig() {
        try {
            AiConfigDialogController.open(connectionTabPane.getScene().getWindow());
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * Menu IA > Chat con las BD: la ventana del chat (no modal) con las conexiones abiertas de esta ventana.
     */
    @FXML
    private void onOpenAiChat() {
        try {
            AiChatWindowController.open(connectionTabPane.getScene().getWindow(), () -> Set.copyOf(connectionTabsByUuid.keySet()));
        }
        catch (RuntimeException e) {
            showError(e);
        }
    }

    /**
     * Archivo > Restablecer espacio de trabajo: como si se entrara por primera vez en lo que recuerda la ventana
     * (filtros, BD activa, carpetas, ultimo fichero y pestañas de query). Cierra antes las conexiones abiertas, porque
     * al cerrarse guardan sus pestañas; las conexiones guardadas, el tema, el idioma y el historial no se tocan.
     */
    @FXML
    private void onResetWorkspace() {
        String message = __("Se borran los filtros, la BD activa de cada conexión, las carpetas y el último fichero recordados y las pestañas de query guardadas. Las conexiones, el tema, el idioma y el historial se quedan.");
        if (!connectionTabPane.getTabs().isEmpty()) message += "\n\n" + __("Se cierran las conexiones abiertas.");
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        alert.setHeaderText(__("¿Restablecer el espacio de trabajo?"));
        alert.initOwner(connectionTabPane.getScene().getWindow());
        ThemeComponent.getInstance().applyTo(alert);
        if (alert.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;

        closeAllConnectionTabs();
        try {
            ResetWorkspaceService.getInstance().invoke(ResetWorkspaceDto.fromPrimitives(Primitives.of()));
        }
        catch (RuntimeException e) {
            showError(e);
            return;
        }
        workspaceFiltersController.clear();
    }

    @FXML
    private void onExit() {
        saveWorkspace();
        Platform.exit();
    }

    /**
     * Cada motor trae su vista: los SQL, editor (y su arbol bajo la conexion, en el panel); Redis y MongoDB, su
     * navegador + consola. Una pestaña por conexion: si ya esta abierta, se pone delante.
     */
    private void openConnectionTab(Map<String, Object> connection) {
        String connectionUuid = getTrimmedString(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
        Tab openTab = connectionTabsByUuid.get(connectionUuid);
        if (openTab != null) {
            connectionTabPane.getSelectionModel().select(openTab);
            return;
        }
        String dbEngine = getTrimmedString(connection.get(ConnectionsKeyEnum.DB_ENGINE));
        String viewPath = DbEngineEnum.REDIS.equals(dbEngine) ? PATH_REDIS_TAB : DbEngineEnum.MONGODB.equals(dbEngine) ? PATH_MONGO_TAB : PATH_CONNECTION_TAB;
        FXMLLoader fxmlLoader = new FXMLLoader(MainWindowController.class.getResource(viewPath), TranslatorResourceBundle.getInstance());
        Parent connectionTabRoot;
        try {
            connectionTabRoot = fxmlLoader.load();
        }
        catch (IOException e) {
            showAndLogError(e);
            return;
        }

        ConnectionViewController connectionTabController = fxmlLoader.getController();
        // el dialogo de copia solo ofrece como destino las conexiones abiertas
        if (connectionTabController instanceof ConnectionTabController sqlConnectionTabController) {
            sqlConnectionTabController.setOpenConnectionUuidsSupplier(() -> Set.copyOf(connectionTabsByUuid.keySet()));
        }
        try {
            connectionTabController.setup(connection);
        }
        catch (RuntimeException e) {
            showError(e);
            return;
        }

        Tab connectionTab = new Tab();
        connectionTab.setContent(connectionTabRoot);
        connectionTabHeaderView.setConnectionTabHeader(connectionTab, connection);
        new ConnectionTabContextMenu(connectionTabPane, connectionsPanelController).install(connectionTab, connectionUuid);
        // lo mismo al cerrar la pestaña con su X que al "Desconectar" del panel (quitar la pestaña a mano no lanza onClosed)
        Runnable releaseConnection = () -> {
            connectionTabsByUuid.remove(connectionUuid);
            connectionReleasersByUuid.remove(connectionUuid);
            connectionControllersByUuid.remove(connectionUuid);
            connectionTabController.close();
            connectionsPanelController.detachTree(connectionUuid);
        };
        connectionTab.setOnClosed(event -> releaseConnection.run());
        connectionReleasersByUuid.put(connectionUuid, releaseConnection);
        connectionControllersByUuid.put(connectionUuid, connectionTabController);
        connectionTabsByUuid.put(connectionUuid, connectionTab);
        connectionTabPane.getTabs().add(connectionTab);
        connectionTabPane.getSelectionModel().select(connectionTab);
        connectionsPanelController.markConnectionOpen(connectionUuid);
        ConnectionTreeHandler connectionTreeHandler = connectionTabController.getConnectionTreeHandler();
        if (connectionTreeHandler != null) connectionsPanelController.attachTree(connectionUuid, connectionTreeHandler);
    }
}
