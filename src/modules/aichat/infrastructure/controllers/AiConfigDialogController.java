package modules.aichat.infrastructure.controllers;

import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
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

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatUiEnum;
import modules.aichat.domain.services.NormalizeBaseUrlService;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.listaimodels.ListAiModelsDto;
import modules.aichat.application.listaimodels.ListAiModelsResultDto;
import modules.aichat.application.saveaiconfig.SaveAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.listaimodels.ListAiModelsService;
import modules.aichat.application.saveaiconfig.SaveAiConfigService;

/**
 * "Configurar IA": la URL base de la API, la key (cifrada al guardar), el modelo (de la lista que devuelve la API) y
 * el maximo de filas que la IA puede traer por consulta. Sin modelo por defecto: se elige de la lista.
 */
public final class AiConfigDialogController extends AbstractAiChatFxController {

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
    private CheckBox writeWithoutSessionGuardCheck;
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
        LoadedDialog<AiConfigDialogController> loadedDialog = loadDialog(AiConfigDialogController.class, AiChatUiEnum.PATH_CONFIG_DIALOG, owner, __("Configurar IA"));
        loadedDialog.controller().setup();
        loadedDialog.stage().show();
    }

    private void setup() {
        apiKeyTextField.textProperty().bindBidirectional(apiKeyField.textProperty());
        maxRowsSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(
            AiChatConfigEnum.MAX_ROWS_MIN, AiChatConfigEnum.MAX_ROWS_MAX, AiChatConfigEnum.MAX_ROWS_DEFAULT
        ));

        GetAiConfigResultDto getAiConfigResultDto = GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
        baseUrlField.textProperty().addListener((observable, oldBaseUrl, newBaseUrl) -> refreshInsecureUrlWarning());
        baseUrlField.setText(getAiConfigResultDto.getBaseUrl());
        refreshInsecureUrlWarning();
        apiKeyField.setText(getAiConfigResultDto.getApiKey());
        maxRowsSpinner.getValueFactory().setValue(Math.clamp(getAiConfigResultDto.getMaxRows(), AiChatConfigEnum.MAX_ROWS_MIN, AiChatConfigEnum.MAX_ROWS_MAX));
        writeWithoutSessionGuardCheck.setSelected(getAiConfigResultDto.isWriteWithoutSessionGuard());
        if (!getAiConfigResultDto.getModel().isEmpty()) {
            modelComboBox.getItems().setAll(getAiConfigResultDto.getModel());
            modelComboBox.setValue(getAiConfigResultDto.getModel());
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
            AiChatUiEnum.THREAD_LIST_MODELS
        );
    }

    private void onModelsLoaded(ListAiModelsResultDto listAiModelsResultDto) {
        setBusy(false);
        String chosenModel = getChosenModel();
        modelComboBox.getItems().setAll(listAiModelsResultDto.getModelIds());
        if (!chosenModel.isEmpty()) modelComboBox.setValue(chosenModel);
        setStatus(__("Conexión correcta: {0} modelos", listAiModelsResultDto.getModelIds().size()));
        refreshInsecureUrlWarning();
    }

    /**
     * Con http:// la API key viaja sin cifrar: se avisa en la etiqueta de estado, sin impedir guardar (un servidor local
     * como Ollama va por http). Si la URL ya es https, se quita solo el aviso, no otro mensaje.
     */
    private void refreshInsecureUrlWarning() {
        String warning = __("Aviso: con http:// la API key viaja sin cifrar.");
        String status = statusLabel.getText() == null ? "" : statusLabel.getText();
        if (NormalizeBaseUrlService.getInstance().isInsecure(baseUrlField.getText())) {
            if (!status.contains(warning)) statusLabel.setText(status.isEmpty() ? warning : status + " · " + warning);
        }
        else if (status.contains(warning)) {
            statusLabel.setText(status.replace(" · " + warning, "").replace(warning, "").trim());
        }
    }

    @Override
    protected String getAiBaseUrl() {
        return baseUrlField.getText();
    }

    private void onModelsFailed(Throwable throwable) {
        setBusy(false);
        setStatus(getLoggedErrorMessage(throwable));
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
                AiChatKeyEnum.MAX_ROWS, maxRowsSpinner.getValue(),
                AiChatKeyEnum.IS_WRITE_WITHOUT_SESSION_GUARD, writeWithoutSessionGuardCheck.isSelected()
            )));
            ((Stage) saveButton.getScene().getWindow()).close();
        }
        catch (RuntimeException e) {
            setStatus(getLoggedErrorMessage(e));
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
