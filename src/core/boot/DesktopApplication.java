package core.boot;

import java.io.IOException;
import java.io.UncheckedIOException;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import modules.shared.domain.enums.SharedMessageEnum;
import modules.shared.infrastructure.components.fonts.FontsComponent;
import modules.shared.infrastructure.components.icons.AppLogo;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.factories.DbFactory;

import modules.connections.infrastructure.factories.MongoSessionFactory;
import modules.connections.infrastructure.factories.RedisSessionFactory;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import core.config.TranslatorResourceBundle;
import static core.config.Global.__;

/**
 * La Application de JavaFX: tiene que ser publica y con constructor sin argumentos (la instancia JavaFX).
 */
public final class DesktopApplication extends Application {

    public static final String APP_TITLE = "aidbs";
    public static final String PATH_STYLES = ThemeComponent.PATH_STYLES;
    private static final String PATH_MAIN_WINDOW = "/modules/workspace/infrastructure/views/main-window.fxml";
    // tamaño inicial de la ventana principal
    private static final double MAIN_WINDOW_WIDTH = 1200;
    private static final double MAIN_WINDOW_HEIGHT = 760;

    @Override
    public void start(Stage stage) {
        ErrorLogComponent.getInstance().install();
        loadFonts();
        Parent root;
        try {
            root = new FXMLLoader(DesktopApplication.class.getResource(PATH_MAIN_WINDOW), TranslatorResourceBundle.getInstance()).load();
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        Scene scene = new Scene(root, MAIN_WINDOW_WIDTH, MAIN_WINDOW_HEIGHT);
        ThemeComponent.getInstance().applyTo(scene);
        stage.setTitle(APP_TITLE);
        AppLogo.getInstance().applyToAllWindows();
        stage.setScene(scene);
        stage.show();
    }

    /**
     * Las fuentes de la app: la que no carga va a errors.log y el CSS cae a la siguiente de su lista (no impide arrancar).
     */
    private void loadFonts() {
        FontsComponent fontsComponent = FontsComponent.getInstance();
        for (String fontFile : FontsComponent.FONT_FILES) {
            try {
                fontsComponent.load(fontFile);
            }
            catch (IOException e) {
                ErrorLogComponent.getInstance().logError(__(SharedMessageEnum.COULD_NOT_LOAD_FONT_X_X, fontFile, e.getMessage()));
            }
        }
    }

    @Override
    public void stop() {
        TargetSessionFactory.getInstance().closeAll();
        RedisSessionFactory.getInstance().closeAll();
        MongoSessionFactory.getInstance().closeAll();
        DbFactory.getInstance().closeAll();
    }
}
