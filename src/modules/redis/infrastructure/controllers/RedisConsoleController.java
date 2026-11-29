package modules.redis.infrastructure.controllers;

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

import modules.redis.application.executecommand.ExecuteRedisCommandDto;
import modules.redis.application.executecommand.ExecuteRedisCommandService;

/**
 * La consola de la pestaña Redis, como redis-cli (redis-console.fxml, incluida en redis-tab.fxml): su propia sesion y
 * su cola (RedisSessionWorker), historial con las flechas y, en produccion, confirmar lo destructivo (428).
 */
public final class RedisConsoleController extends AbstractFxController {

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
    private RedisSessionWorker consoleWorker;
    private final ConsoleHistoryComponent consoleHistoryComponent = ConsoleHistoryComponent.getInstance();

    @FXML
    private void initialize() {
        consoleInputField.setOnKeyPressed(keyEvent -> {
            if (keyEvent.getCode() == KeyCode.UP) showConsoleHistory(-1);
            if (keyEvent.getCode() == KeyCode.DOWN) showConsoleHistory(1);
        });
    }

    /**
     * Lo llama la pestaña al abrirse: la sesion de la consola, su cola y la BD de la conexion en el prompt.
     */
    void setup(String connectionUuid, String consoleSessionKey, RedisSessionWorker consoleWorker, String databaseName) {
        this.connectionUuid = connectionUuid;
        this.consoleSessionKey = consoleSessionKey;
        this.consoleWorker = consoleWorker;
        consolePromptLabel.setText("db" + (databaseName.isEmpty() ? "0" : databaseName) + ">");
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
        runCommandButton.setDisable(true);
        consoleWorker.run(
            () -> ExecuteRedisCommandService.getInstance().invoke(ExecuteRedisCommandDto.fromPrimitives(Primitives.of(
                "connectionUuid", connectionUuid, "sessionKey", consoleSessionKey, "commandLine", commandLine, "isConfirmed", isConfirmed
            ))),
            executeRedisCommandResultDto -> {
                runCommandButton.setDisable(false);
                appendConsole(commandLine, executeRedisCommandResultDto.getOutput() + "\n(" + executeRedisCommandResultDto.getElapsedMs() + " ms)");
                consolePromptLabel.setText("db" + executeRedisCommandResultDto.getCurrentDatabase() + ">");
            },
            throwable -> {
                runCommandButton.setDisable(false);
                if (isPreconditionRequired(throwable) && isProductionConfirmed(__("Operación destructiva en PRODUCCIÓN"), throwable.getMessage())) {
                    runCommand(commandLine, true);
                    return;
                }
                appendConsole(commandLine, SharedConfigEnum.CONSOLE_ERROR_PREFIX + getErrorMessage(throwable));
            }
        );
    }

    private void appendConsole(String commandLine, String output) {
        consoleOutputArea.appendText((consoleOutputArea.getText().isEmpty() ? "" : "\n\n") + consolePromptLabel.getText() + " " + commandLine + "\n" + output);
    }

    private void showConsoleHistory(int step) {
        if (consoleHistoryComponent.isEmpty()) return;
        consoleHistoryComponent.move(step);
        consoleInputField.setText(consoleHistoryComponent.getCurrentCommandLine());
        consoleInputField.positionCaret(consoleInputField.getText().length());
    }
}
