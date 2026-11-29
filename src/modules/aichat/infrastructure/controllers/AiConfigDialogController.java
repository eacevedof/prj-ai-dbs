package modules.aichat.infrastructure.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.controllers.AbstractFxController;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.listaimodels.ListAiModelsDto;
import modules.aichat.application.listaimodels.ListAiModelsResultDto;
import modules.aichat.application.saveaiconfig.SaveAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.listaimodels.ListAiModelsService;
import modules.aichat.application.saveaiconfig.SaveAiConfigService;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * "Configurar IA": la URL base de la API, la key (cifrada al guardar), el modelo (de la lista que devuelve la API) y
 * el maximo de filas que la IA puede traer por consulta. Sin modelo por defecto: se elige de la lista.
 */
public final class AiConfigDialogController extends AbstractFxController {

    private static final String PATH_DIALOG = "/modules/aichat/infrastructure/views/ai-config-dialog.fxml";

    @FXML
    private TextField baseUrlField;
    @FXML
    private PasswordField apiKeyField;
    @FXML
    private TextField apiKeyTextField;
    @FXML
    private ToggleButton showKeyToggle;
    @FXML
    private ComboBox<String> modelComboBox;
    @FXML
    private Spinner<Integer> maxRowsSpinner;
    @FXML
    private Button testButton;
    @FXML
    private Label statusLabel;
    @FXML
    private Button saveButton;
    @FXML
    private Button cancelButton;

    /**
     * Abre el dialogo (no bloquea) con la configuracion guardada.
     */
    public static void open(Window owner) {
        LoadedDialog<AiConfigDialogController> loadedDialog = loadDialog(AiConfigDialogController.class, PATH_DIALOG, owner, __("Configurar IA"));
        loadedDialog.controller().setup();
        loadedDialog.stage().show();
    }

    private void setup() {
        apiKeyTextField.textProperty().bindBidirectional(apiKeyField.textProperty());
        maxRowsSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(
            AiChatConfigEnum.MAX_ROWS_MIN, AiChatConfigEnum.MAX_ROWS_MAX, AiChatConfigEnum.MAX_ROWS_DEFAULT
        ));

        GetAiConfigResultDto config = GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
        baseUrlField.setText(config.getBaseUrl());
        apiKeyField.setText(config.getApiKey());
        maxRowsSpinner.getValueFactory().setValue(Math.clamp(config.getMaxRows(), AiChatConfigEnum.MAX_ROWS_MIN, AiChatConfigEnum.MAX_ROWS_MAX));
        if (!config.getModel().isEmpty()) {
            modelComboBox.getItems().setAll(config.getModel());
            modelComboBox.setValue(config.getModel());
        }
    }

    @FXML
    private void onToggleShowKey() {
        boolean isShown = showKeyToggle.isSelected();
        apiKeyTextField.setVisible(isShown);
        apiKeyTextField.setManaged(isShown);
        apiKeyField.setVisible(!isShown);
        apiKeyField.setManaged(!isShown);
        showKeyToggle.setText(isShown ? __("Ocultar") : __("Mostrar"));
    }

    /**
     * Pide la lista de modelos con lo escrito en el formulario (sin guardar) en segundo plano.
     */
    @FXML
    private void onTestConnection() {
        ListAiModelsDto listAiModelsDto = ListAiModelsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, baseUrlField.getText(),
            AiChatKeyEnum.API_KEY, apiKeyField.getText()
        ));
        setBusy(true);
        setStatus(__("Conectando..."));
        runInBackground(
            () -> ListAiModelsService.getInstance().invoke(listAiModelsDto),
            this::onModelsLoaded,
            this::onModelsFailed,
            "ai-list-models"
        );
    }

    private void onModelsLoaded(ListAiModelsResultDto listAiModelsResultDto) {
        setBusy(false);
        String chosenModel = getChosenModel();
        modelComboBox.getItems().setAll(listAiModelsResultDto.getModelIds());
        if (!chosenModel.isEmpty()) modelComboBox.setValue(chosenModel);
        setStatus(__("Conexión correcta: {0} modelos", listAiModelsResultDto.getModelIds().size()));
    }

    private void onModelsFailed(Throwable throwable) {
        setBusy(false);
        setStatus(getErrorMessage(throwable));
    }

    @FXML
    private void onSave() {
        // un valor escrito a mano en el spinner solo cuenta si se confirma antes
        maxRowsSpinner.increment(0);
        try {
            SaveAiConfigService.getInstance().invoke(SaveAiConfigDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.BASE_URL, baseUrlField.getText(),
                AiChatKeyEnum.API_KEY, apiKeyField.getText(),
                AiChatKeyEnum.MODEL, getChosenModel(),
                AiChatKeyEnum.MAX_ROWS, maxRowsSpinner.getValue()
            )));
            ((Stage) saveButton.getScene().getWindow()).close();
        }
        catch (AiChatException e) {
            setStatus(e.getMessage());
        }
    }

    @FXML
    private void onCancel() {
        ((Stage) cancelButton.getScene().getWindow()).close();
    }

    private String getChosenModel() {
        return modelComboBox.getEditor().getText().trim();
    }

    private void setBusy(boolean isBusy) {
        testButton.setDisable(isBusy);
        saveButton.setDisable(isBusy);
    }

    private void setStatus(String status) {
        statusLabel.setText(status);
    }
}
