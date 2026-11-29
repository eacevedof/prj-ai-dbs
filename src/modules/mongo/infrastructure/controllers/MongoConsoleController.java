package modules.mongo.infrastructure.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

import modules.shared.domain.enums.SharedConfigEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.console.ConsoleHistoryComponent;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.mongo.domain.enums.MongoConfigEnum;
import modules.mongo.application.executecommand.ExecuteMongoCommandDto;
import modules.mongo.application.executecommand.ExecuteMongoCommandService;

/**
 * La consola de la pestaña MongoDB, tipo mongosh (mongo-console.fxml, incluida en mongo-tab.fxml): su propia sesion,
 * la BD de trabajo en el prompt (la cambia un use o elegir una BD en el arbol), historial con las flechas y, en
 * produccion, confirmar lo destructivo (428).
 */
public final class MongoConsoleController extends AbstractFxController {

    @FXML
    private TextArea consoleOutputArea;
    @FXML
    private Label consolePromptLabel;
    @FXML
    private TextField consoleInputField;
    @FXML
    private Button runCommandButton;

    private String connectionUuid = "";
    private String consoleSessionKey = "";
    private String consoleDatabase = MongoConfigEnum.DEFAULT_CONSOLE_DATABASE;
    private final ConsoleHistoryComponent consoleHistoryComponent = ConsoleHistoryComponent.getInstance();

    @FXML
    private void initialize() {
        consoleInputField.setOnKeyPressed(keyEvent -> {
            if (keyEvent.getCode() == KeyCode.UP) showConsoleHistory(-1);
            if (keyEvent.getCode() == KeyCode.DOWN) showConsoleHistory(1);
        });
    }

    /**
     * Lo llama la pestaña al abrirse: la sesion de la consola y la BD de la conexion (vacia = la de por defecto).
     */
    void setup(String connectionUuid, String consoleSessionKey, String databaseName) {
        this.connectionUuid = connectionUuid;
        this.consoleSessionKey = consoleSessionKey;
        useDatabase(databaseName.isEmpty() ? MongoConfigEnum.DEFAULT_CONSOLE_DATABASE : databaseName);
    }

    /**
     * La BD de trabajo de la consola: la de la BD o coleccion elegida en el arbol.
     */
    void useDatabase(String databaseName) {
        consoleDatabase = databaseName;
        consolePromptLabel.setText(consoleDatabase + ">");
    }

    @FXML
    private void onRunCommand() {
        runCommand(consoleInputField.getText().trim(), false);
    }

    private void runCommand(String commandLine, boolean isConfirmed) {
        if (commandLine.isEmpty()) return;
        if (!isConfirmed) {
            consoleHistoryComponent.add(commandLine);
            consoleInputField.clear();
        }
        String databaseName = consoleDatabase;
        runCommandButton.setDisable(true);
        runInBackground(
            () -> ExecuteMongoCommandService.getInstance().invoke(ExecuteMongoCommandDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", consoleSessionKey, "databaseName", databaseName,
                "commandLine", commandLine, "isConfirmed", isConfirmed
            ))),
            executeMongoCommandResultDto -> {
                runCommandButton.setDisable(false);
                appendConsole(databaseName, commandLine, executeMongoCommandResultDto.getOutput() + (executeMongoCommandResultDto.isError() ? "" : "\n(" + executeMongoCommandResultDto.getElapsedMs() + " ms)"));
                consoleDatabase = executeMongoCommandResultDto.getCurrentDatabase();
                consolePromptLabel.setText(consoleDatabase + ">");
            },
            throwable -> {
                runCommandButton.setDisable(false);
                if (isPreconditionRequired(throwable) && isProductionConfirmed(__("Operación destructiva en PRODUCCIÓN"), throwable.getMessage())) {
                    runCommand(commandLine, true);
                    return;
                }
                appendConsole(databaseName, commandLine, SharedConfigEnum.CONSOLE_ERROR_PREFIX + getErrorMessage(throwable));
            },
            "mongo-command"
        );
    }

    private void appendConsole(String databaseName, String commandLine, String output) {
        consoleOutputArea.appendText((consoleOutputArea.getText().isEmpty() ? "" : "\n\n") + databaseName + "> " + commandLine + "\n" + output);
    }

    private void showConsoleHistory(int step) {
        if (consoleHistoryComponent.isEmpty()) return;
        consoleHistoryComponent.move(step);
        consoleInputField.setText(consoleHistoryComponent.getCurrentCommandLine());
        consoleInputField.positionCaret(consoleInputField.getText().length());
    }
}
