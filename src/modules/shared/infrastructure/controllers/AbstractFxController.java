package modules.shared.infrastructure.controllers;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.NoSuchFileException;
import java.sql.SQLException;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javafx.concurrent.Task;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import core.boot.ErrorLogComponent;
import core.config.TranslatorResourceBundle;
import static core.config.Global.__;

import modules.shared.domain.enums.ExceptionEnum;
import modules.shared.domain.enums.SharedMessageEnum;
import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.domain.services.SqlErrorCode;
import modules.shared.infrastructure.components.files.FolderOpenerComponent;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.domain.exceptions.InfraException;
import modules.shared.domain.exceptions.InterfaceException;

/**
 * Lo comun de los controllers de JavaFX: como se ensena un error. Una excepcion controlada (InterfaceException) se
 * muestra con su mensaje; un error de la BD destino (SQLException, que los servicios dejan subir hasta aqui) con su
 * codigo; un fallo de fichero (IOException, que tambien sube: volcado, ejecutar fichero SQL) con la ruta; cualquier otra
 * es un fallo inesperado y se ensena con su clase para poder rastrearla. Tambien lo que repiten: el trabajo en segundo
 * plano, la confirmacion de produccion (428) y la carga de un dialogo FXML.
 */
public abstract class AbstractFxController {

    protected String getErrorMessage(Throwable throwable) {
        if (throwable instanceof InterfaceException) {
            return throwable.getMessage();
        }
        if (throwable instanceof InfraException infraException && infraException.getCause() instanceof SQLException) {
            return getErrorMessage(infraException.getCause());
        }
        if (throwable instanceof SQLException sqlException) {
            return __(SharedMessageEnum.SQL_ERROR_X_X, SqlErrorCode.getInstance().getCode(sqlException), sqlException.getMessage());
        }
        if (throwable instanceof NoSuchFileException noSuchFileException) {
            return __(SharedMessageEnum.FILE_X_NOT_FOUND, noSuchFileException.getFile());
        }
        if (throwable instanceof AccessDeniedException accessDeniedException) {
            return __(SharedMessageEnum.FILE_X_ACCESS_DENIED, accessDeniedException.getFile());
        }
        if (throwable instanceof IOException ioException) {
            return __(SharedMessageEnum.FILE_ERROR_X_X, ioException.getClass().getSimpleName(), ioException.getMessage());
        }
        return __(SharedMessageEnum.UNEXPECTED_ERROR) + ": " + throwable.getClass().getSimpleName() + " " + throwable.getMessage();
    }

    protected void showError(Throwable throwable) {
        showErrorMessage(getErrorMessage(throwable));
    }

    /**
     * Un fallo que no deberia pasar (una vista FXML que no carga): a errors.log con su traza y el dialogo de error, en
     * vez de que la app "no haga nada".
     */
    protected void showAndLogError(Throwable throwable) {
        ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), throwable);
        showError(throwable);
    }

    protected void showErrorMessage(String errorMessage) {
        Alert alert = new Alert(Alert.AlertType.ERROR, errorMessage, ButtonType.OK);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    protected boolean isConfirmed(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setHeaderText(null);
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }

    /**
     * Para borrar, como SQLyog: siempre se pregunta y el boton por defecto es No (un Intro de mas no borra nada).
     */
    protected boolean isDeleteConfirmed(String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.YES, ButtonType.NO);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setHeaderText(null);
        ((Button) alert.getDialogPane().lookupButton(ButtonType.YES)).setDefaultButton(false);
        Button noButton = (Button) alert.getDialogPane().lookupButton(ButtonType.NO);
        noButton.setDefaultButton(true);
        alert.setOnShown(event -> noButton.requestFocus());
        return alert.showAndWait().filter(ButtonType.YES::equals).isPresent();
    }
    /**
     * El trabajo en un hilo daemon (todo lo que hace red o disco, para no congelar la ventana); el resultado o el fallo
     * vuelven al hilo de JavaFX.
     */
    protected <T> void runInBackground(Callable<T> work, Consumer<T> onSucceeded, Consumer<Throwable> onFailed, String threadName) {
        Task<T> backgroundTask = new Task<>() {
            @Override
            protected T call() throws Exception {
                return work.call();
            }
        };
        backgroundTask.setOnSucceeded(event -> onSucceeded.accept(backgroundTask.getValue()));
        backgroundTask.setOnFailed(event -> onFailed.accept(backgroundTask.getException()));
        startDaemon(backgroundTask, threadName);
    }

    /**
     * Una Task ya montada (o un cierre de sesiones) en un hilo daemon: no impide cerrar la app.
     */
    protected void startDaemon(Runnable backgroundWork, String threadName) {
        Thread daemonThread = new Thread(backgroundWork, threadName);
        daemonThread.setDaemon(true);
        daemonThread.start();
    }

    /**
     * "Abrir carpeta contenedora" (FolderOpenerComponent) en un hilo daemon: el explorador puede tardar. Si no se puede
     * lanzar, el fallo va a errors.log (la ventana ya no espera).
     * @throws IllegalArgumentException si no hay carpeta que abrir
     */
    protected void openFolderOf(String filePath) {
        FolderOpenerComponent folderOpenerComponent = FolderOpenerComponent.getInstance();
        File folder = folderOpenerComponent.getExistingFolder(filePath);
        if (folder == null) throw new IllegalArgumentException(filePath);
        startDaemon(() -> {
            try {
                folderOpenerComponent.open(filePath);
            }
            catch (IOException | RuntimeException e) {
                ErrorLogComponent.getInstance().logError(__(SharedMessageEnum.COULD_NOT_OPEN_FOLDER_X_X, folder, e.getMessage()));
            }
        }, "open-folder");
    }

    /**
     * 428 de un servicio: la conexion es de produccion y hay que confirmar antes de repetir con isConfirmed.
     */
    protected boolean isPreconditionRequired(Throwable throwable) {
        return throwable instanceof InterfaceException interfaceException && interfaceException.getCode() == ExceptionEnum.CODE_PRECONDITION_REQUIRED;
    }

    /**
     * Aviso de produccion, con la clase production-alert en todos los modulos (editor, Mongo, Redis): el boton por
     * defecto es Cancelar, asi un Enter por inercia no lanza lo destructivo.
     */
    protected boolean isProductionConfirmed(String headerText, String message) {
        ButtonType executeButtonType = new ButtonType(__("Ejecutar en producción"), ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.WARNING, message, executeButtonType, ButtonType.CANCEL);
        ThemeComponent.getInstance().applyTo(alert);
        alert.setTitle(__("Conexión de producción"));
        alert.setHeaderText(headerText);
        ((Button) alert.getDialogPane().lookupButton(executeButtonType)).setDefaultButton(false);
        ((Button) alert.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        alert.getDialogPane().getStyleClass().add(SharedStyleEnum.PRODUCTION_ALERT);
        return alert.showAndWait().filter(executeButtonType::equals).isPresent();
    }

    /**
     * Un dialogo modal desde su FXML (traducido y con el tema): su controller y su Stage, sin mostrar. Lo usan los
     * open(...) estaticos de los dialogos (tolerados, DDD 42), por eso es estatico.
     * @throws UncheckedIOException si el FXML no carga
     */
    protected static <C> LoadedDialog<C> loadDialog(Class<?> viewOwnerClass, String fxmlPath, Window owner, String title) {
        FXMLLoader fxmlLoader = new FXMLLoader(viewOwnerClass.getResource(fxmlPath), TranslatorResourceBundle.getInstance());
        Parent dialogRoot;
        try {
            dialogRoot = fxmlLoader.load();
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Stage dialogStage = new Stage();
        dialogStage.initOwner(owner);
        dialogStage.initModality(Modality.WINDOW_MODAL);
        dialogStage.setTitle(title);
        Scene dialogScene = new Scene(dialogRoot);
        ThemeComponent.getInstance().applyTo(dialogScene);
        dialogStage.setScene(dialogScene);
        return new LoadedDialog<>(fxmlLoader.getController(), dialogStage);
    }

    /**
     * Lo que da loadDialog: el controller del FXML y la ventana del dialogo.
     */
    protected record LoadedDialog<C>(C controller, Stage stage) {
    }
}
