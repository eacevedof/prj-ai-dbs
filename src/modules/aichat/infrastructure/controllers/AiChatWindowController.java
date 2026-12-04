package modules.aichat.infrastructure.controllers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import javafx.application.Platform;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.enums.SharedStyleEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.theme.ThemeComponent;
import modules.shared.infrastructure.components.uuid.UuidGenerator;

import core.boot.ErrorLogComponent;
import core.config.TranslatorResourceBundle;
import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatUiEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.domain.services.NormalizeBaseUrlService;
import modules.aichat.application.cancelaistatement.CancelAiChatStatementDto;
import modules.aichat.application.closeaichatsessions.CloseAiChatSessionsDto;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsDto;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsResultDto;
import modules.aichat.application.saveaidataconsent.SaveAiDataConsentDto;
import modules.aichat.application.sendchatmessage.SendChatMessageDto;
import modules.aichat.application.sendchatmessage.SendChatMessageResultDto;
import modules.aichat.application.cancelaistatement.CancelAiChatStatementService;
import modules.aichat.application.closeaichatsessions.CloseAiChatSessionsService;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsService;
import modules.aichat.application.saveaidataconsent.SaveAiDataConsentService;
import modules.aichat.application.sendchatmessage.SendChatMessageService;
import modules.aichat.infrastructure.components.AiChatProgressListener;
import modules.aichat.infrastructure.components.AiChatProgressTracker;

/**
 * "Chat con las BD" (feature 54, fase 2): una conversacion con la IA que consulta las conexiones abiertas marcadas en la
 * lista. Ventana no modal y una sola a la vez (si ya esta abierta, se pone delante). Lo que hace red va en segundo plano
 * (runInBackground / startDaemon); lo que llega desde el hilo del servicio (el progreso) vuelve con Platform.runLater.
 * La fila de la lista, su celda, el cuadro de texto y el dialogo del permiso de escritura son clases propias del paquete.
 */
public final class AiChatWindowController extends AbstractAiChatFxController {

    private static AiChatWindowController openedController;

    @FXML
    private ListView<AiChatConnectionRow> connectionsList;
    @FXML
    private Label noConnectionLabel;
    @FXML
    private Label modelLabel;
    @FXML
    private ScrollPane conversationScroll;
    @FXML
    private VBox conversationBox;
    @FXML
    private TextArea inputArea;
    @FXML
    private Button sendButton;
    @FXML
    private Button stopButton;
    @FXML
    private Button newConversationButton;
    @FXML
    private Label statusLabel;

    private final Map<String, AiChatConnectionRow> rowsByUuid = new LinkedHashMap<>();
    private final AiChatProgressListener aiChatProgressListener = new AiChatProgressListener() {
        @Override
        public void onThinking() {
            Platform.runLater(() -> setStatus(__("Pensando…")));
        }

        @Override
        public void onToolStarted(String toolName, String summary) {
            Platform.runLater(() -> addLiveStep(summary));
        }

        @Override
        public void onToolFinished(boolean isError) {
            Platform.runLater(() -> markLastLiveStep(isError));
        }

        @Override
        public CompletableFuture<String> onWriteRequested(Map<String, Object> writeRequest) {
            CompletableFuture<String> approval = new CompletableFuture<>();
            Platform.runLater(() -> AiChatWriteApprovalDialog.getInstance().ask(stage, writeRequest, approval));
            return approval;
        }
    };
    private Stage stage;
    private Supplier<Set<String>> openConnectionUuids;
    private String chatId;
    private List<Map<String, Object>> conversation = new ArrayList<>();
    private VBox liveBox;
    private Label lastLiveStep;
    private boolean isBusy;

    /**
     * Abre el chat (no bloquea). Si ya esta abierto, se pone delante.
     * @param openConnectionUuids las conexiones abiertas ahora mismo en la ventana principal
     * @throws UncheckedIOException si el FXML no carga
     */
    public static void open(Window owner, Supplier<Set<String>> openConnectionUuids) {
        if (openedController != null) {
            openedController.stage.toFront();
            return;
        }
        FXMLLoader fxmlLoader = new FXMLLoader(AiChatWindowController.class.getResource(AiChatUiEnum.PATH_WINDOW), TranslatorResourceBundle.getInstance());
        Parent root;
        try {
            root = fxmlLoader.load();
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        AiChatWindowController aiChatWindowController = fxmlLoader.getController();
        aiChatWindowController.show(owner, openConnectionUuids, root);
        openedController = aiChatWindowController;
    }

    /**
     * Pinta una respuesta ya recibida: los pasos de herramienta y el texto final. Lo usa el envio al terminar y el render
     * de pruebas (C:\projects\claude-tmp\ai-dbs-aichat).
     */
    public void showResult(SendChatMessageResultDto sendChatMessageResultDto) {
        for (Map<String, Object> step : sendChatMessageResultDto.getToolSteps()) {
            boolean isError = Primitives.getBool(step.get(AiChatKeyEnum.IS_ERROR));
            String toolName = String.valueOf(step.get(AiChatKeyEnum.TOOL_NAME));
            String summary = String.valueOf(step.get(AiChatKeyEnum.SUMMARY));
            String connectionName = Primitives.getTrimmedString(step.get(AiChatKeyEnum.CONNECTION_NAME));
            String text = connectionName.isEmpty() ? summary : connectionName + AiChatUiEnum.STEP_SEPARATOR + summary;
            conversationBox.getChildren().add(getStepLabel(text, summary, toolName, isError));
        }
        if (!sendChatMessageResultDto.getAnswer().isEmpty()) {
            addAiMessage(sendChatMessageResultDto.getAnswer());
        }
        else if (sendChatMessageResultDto.isCancelled()) {
            addNotice(__("Respuesta parada"));
        }
        scrollToEnd();
    }

    /**
     * Pinta el mensaje del usuario en la conversacion.
     */
    public void addUserMessage(String userText) {
        addMessage(__("Tú"), new AiChatMessageArea(userText));
    }

    private void show(Window owner, Supplier<Set<String>> openConnectionUuidsSupplier, Parent root) {
        this.openConnectionUuids = openConnectionUuidsSupplier;
        this.chatId = getNewChatId();
        this.stage = new Stage();
        stage.initOwner(owner);
        stage.initModality(Modality.NONE);
        stage.setTitle(__("Chat con las BD"));
        Scene scene = new Scene(root);
        ThemeComponent.getInstance().applyTo(scene);
        stage.setScene(scene);
        stage.setOnHidden(event -> onClosed());
        stage.focusedProperty().addListener((observable, wasFocused, isFocused) -> {
            if (isFocused) onFocused();
        });

        inputArea.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.ENTER && event.isControlDown()) {
                event.consume();
                onSend();
            }
        });
        connectionsList.setCellFactory(listView -> new AiChatConnectionCell());
        AiChatProgressTracker.getInstance().register(chatId, aiChatProgressListener);
        refreshModelLabel();
        refreshConnections();
        stage.show();
    }

    private void onFocused() {
        refreshModelLabel();
        refreshConnections();
    }

    /**
     * Al cerrar la ventana: se cancela lo que haya, se deja de escuchar y se sueltan las sesiones de la conversacion
     * (fuera del hilo de JavaFX).
     */
    private void onClosed() {
        AiChatProgressTracker.getInstance().cancel(chatId);
        AiChatProgressTracker.getInstance().unregister(chatId);
        AiChatProgressTracker.getInstance().clearWriteGrants(chatId);
        closeSessionsInBackground(chatId);
        openedController = null;
    }

    private void refreshModelLabel() {
        GetAiConfigResultDto getAiConfigResultDto = GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
        modelLabel.setText(__("Modelo: {0}", getAiConfigResultDto.getModel().isEmpty() ? __("sin configurar") : getAiConfigResultDto.getModel()));
    }

    /**
     * Pone en la lista las conexiones abiertas con sus valores por defecto (GetAiConnectionDefaultsService). Las que ya
     * no estan salen de la lista y se cierran sus sesiones del chat.
     */
    private void refreshConnections() {
        Set<String> openUuids = openConnectionUuids.get();
        for (String uuid : new ArrayList<>(rowsByUuid.keySet())) {
            if (openUuids.contains(uuid)) continue;
            connectionsList.getItems().remove(rowsByUuid.remove(uuid));
            closeSessionsInBackground(chatId + SessionKeyEnum.SEPARATOR + uuid);
        }
        for (String uuid : openUuids) {
            if (rowsByUuid.containsKey(uuid)) continue;
            AiChatConnectionRow row = getConnectionRow(uuid);
            rowsByUuid.put(uuid, row);
            connectionsList.getItems().add(row);
        }
        connectionsList.getItems().sort(Comparator.comparing(AiChatConnectionRow::name));
        boolean hasRows = !rowsByUuid.isEmpty();
        noConnectionLabel.setVisible(!hasRows);
        noConnectionLabel.setManaged(!hasRows);
    }

    private AiChatConnectionRow getConnectionRow(String connectionUuid) {
        GetAiConnectionDefaultsResultDto getAiConnectionDefaultsResultDto = GetAiConnectionDefaultsService.getInstance().invoke(
            GetAiConnectionDefaultsDto.fromPrimitives(Primitives.of(AiChatKeyEnum.CONNECTION_UUID, connectionUuid))
        );
        return new AiChatConnectionRow(
            connectionUuid,
            getAiConnectionDefaultsResultDto.getConnectionName(),
            getAiConnectionDefaultsResultDto.getDbEngine(),
            getAiConnectionDefaultsResultDto.isProduction(),
            new SimpleBooleanProperty(getAiConnectionDefaultsResultDto.isSelected()),
            new SimpleBooleanProperty(getAiConnectionDefaultsResultDto.isAiWrite())
        );
    }

    @FXML
    private void onSelectAll() {
        setAllSelected(true);
    }

    @FXML
    private void onSelectNone() {
        setAllSelected(false);
    }

    private void setAllSelected(boolean isSelected) {
        for (AiChatConnectionRow row : rowsByUuid.values()) {
            row.selected().set(isSelected);
        }
        connectionsList.refresh();
    }

    @FXML
    private void onConfigure() {
        AiConfigDialogController.open(stage);
    }

    /**
     * Enviar: comprueba la configuracion, el consentimiento y las conexiones; luego pide la respuesta en segundo plano.
     */
    @FXML
    private void onSend() {
        String userText = inputArea.getText().trim();
        if (isBusy || userText.isEmpty()) return;
        refreshModelLabel();
        refreshConnections();

        GetAiConfigResultDto getAiConfigResultDto = GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
        if (!getAiConfigResultDto.isConfigured()) {
            addNoticeWithConfigure(__("La IA no está configurada."));
            return;
        }
        if (!getAiConfigResultDto.isDataConsent()) {
            boolean isAccepted = isConfirmed(__(
                "Los nombres de tablas y columnas y las filas que la IA consulte se envían a {0}. ¿Continuar?",
                NormalizeBaseUrlService.getInstance().getHost(getAiConfigResultDto.getBaseUrl())
            ));
            if (!isAccepted) return;
            SaveAiDataConsentService.getInstance().invoke(SaveAiDataConsentDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.IS_DATA_CONSENT, true
            )));
        }
        List<String> allowedUuids = rowsByUuid.values().stream()
            .filter(row -> row.selected().get())
            .map(AiChatConnectionRow::uuid)
            .toList();
        if (allowedUuids.isEmpty()) {
            setStatus(__("Marca al menos una conexión"));
            return;
        }
        List<String> writeUuids = rowsByUuid.values().stream()
            .filter(row -> row.selected().get() && row.writeSelected().get())
            .map(AiChatConnectionRow::uuid)
            .toList();

        inputArea.clear();
        addUserMessage(userText);
        liveBox = new VBox(AiChatUiEnum.LIVE_STEPS_SPACING);
        conversationBox.getChildren().add(liveBox);
        lastLiveStep = null;
        setBusy(true);
        scrollToEnd();

        SendChatMessageDto sendChatMessageDto = SendChatMessageDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CHAT_ID, chatId,
            AiChatKeyEnum.MESSAGES, new ArrayList<>(conversation),
            AiChatKeyEnum.USER_TEXT, userText,
            AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS, allowedUuids,
            AiChatKeyEnum.WRITE_CONNECTION_UUIDS, writeUuids
        ));
        // un Parar que llego cuando la respuesta anterior ya habia acabado no debe cancelar esta pregunta
        AiChatProgressTracker.getInstance().clearCancelled(chatId);
        runInBackground(
            () -> SendChatMessageService.getInstance().invoke(sendChatMessageDto),
            this::onSendSucceeded,
            this::onSendFailed,
            AiChatUiEnum.THREAD_SEND
        );
    }

    private void onSendSucceeded(SendChatMessageResultDto sendChatMessageResultDto) {
        removeLiveBox();
        conversation = new ArrayList<>(sendChatMessageResultDto.getMessages());
        showResult(sendChatMessageResultDto);
        setBusy(false);
        setStatus(__("Tokens: {0} entrada · {1} salida", getFormattedCount(sendChatMessageResultDto.getPromptTokens()), getFormattedCount(sendChatMessageResultDto.getCompletionTokens())));
    }

    /**
     * Un fallo (la API, la red) se enseña en la conversacion, en rojo; la conversacion anterior no se pierde.
     */
    private void onSendFailed(Throwable throwable) {
        removeLiveBox();
        setBusy(false);
        Label errorLabel = new Label(getLoggedErrorMessage(throwable));
        errorLabel.setWrapText(true);
        errorLabel.getStyleClass().addAll(SharedStyleEnum.QUERY_STATUS, SharedStyleEnum.FORM_MESSAGE_ERROR);
        conversationBox.getChildren().add(errorLabel);
        setStatus("");
        scrollToEnd();
    }

    /**
     * Parar: se marca la conversacion y se para la sentencia SQL en curso, si la hay. Es best effort: un fallo va a
     * errors.log y no se enseña.
     */
    @FXML
    private void onStop() {
        AiChatProgressTracker aiChatProgressTracker = AiChatProgressTracker.getInstance();
        aiChatProgressTracker.cancel(chatId);
        setStatus(__("Parando…"));
        String runningSessionKey = aiChatProgressTracker.getRunningSessionKey(chatId);
        if (runningSessionKey != null) {
            startDaemon(() -> cancelRunningStatement(runningSessionKey), AiChatUiEnum.THREAD_STOP);
        }
    }

    private void cancelRunningStatement(String sessionKey) {
        try {
            CancelAiChatStatementService.getInstance().invoke(CancelAiChatStatementDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.SESSION_KEY, sessionKey
            )));
        }
        catch (SQLException e) {
            ErrorLogComponent.getInstance().log(Thread.currentThread().getName(), e);
        }
    }

    @FXML
    private void onNewConversation() {
        if (isBusy) return;
        AiChatProgressTracker aiChatProgressTracker = AiChatProgressTracker.getInstance();
        String previousChatId = chatId;
        aiChatProgressTracker.unregister(previousChatId);
        aiChatProgressTracker.clearWriteGrants(previousChatId);
        closeSessionsInBackground(previousChatId);
        chatId = getNewChatId();
        aiChatProgressTracker.register(chatId, aiChatProgressListener);
        conversation = new ArrayList<>();
        conversationBox.getChildren().clear();
        setStatus("");
    }

    private void addLiveStep(String summary) {
        if (liveBox == null) return;
        lastLiveStep = getStepLabel(summary, summary, "", false);
        liveBox.getChildren().add(lastLiveStep);
        setStatus(__("Ejecutando…"));
        scrollToEnd();
    }

    private void markLastLiveStep(boolean isError) {
        if (lastLiveStep != null && isError) {
            lastLiveStep.getStyleClass().add(SharedStyleEnum.FORM_MESSAGE_ERROR);
        }
    }

    private void removeLiveBox() {
        if (liveBox != null) {
            conversationBox.getChildren().remove(liveBox);
            liveBox = null;
        }
        lastLiveStep = null;
    }

    /**
     * Una linea pequena por paso: el texto en pantalla, el resumen completo en el tooltip y, en las SQL, el menu
     * "Copiar SQL".
     */
    private Label getStepLabel(String text, String fullSummary, String toolName, boolean isError) {
        Label label = new Label(text);
        label.getStyleClass().add(SharedStyleEnum.QUERY_STATUS);
        label.setWrapText(true);
        label.setTooltip(new Tooltip(fullSummary));
        if (isError) label.getStyleClass().add(SharedStyleEnum.FORM_MESSAGE_ERROR);
        MenuItem copyItem = new MenuItem(AiToolEnum.RUN_SQL.equals(toolName) ? __("Copiar SQL") : __("Copiar"));
        copyItem.setOnAction(event -> {
            ClipboardContent clipboardContent = new ClipboardContent();
            clipboardContent.putString(fullSummary);
            Clipboard.getSystemClipboard().setContent(clipboardContent);
        });
        label.setContextMenu(new ContextMenu(copyItem));
        return label;
    }

    private void addAiMessage(String answer) {
        AiChatMessageArea messageArea = new AiChatMessageArea(answer);
        messageArea.getStyleClass().add(SharedStyleEnum.RESULT_TEXT);
        addMessage(__("IA"), messageArea);
    }

    private void addMessage(String author, AiChatMessageArea messageArea) {
        conversationBox.getChildren().add(new Label(author));
        conversationBox.getChildren().add(messageArea);
        scrollToEnd();
    }

    private void addNotice(String text) {
        Label notice = new Label(text);
        notice.setWrapText(true);
        conversationBox.getChildren().add(notice);
    }

    private void addNoticeWithConfigure(String text) {
        Hyperlink configureLink = new Hyperlink(__("Configurar IA…"));
        configureLink.setOnAction(event -> onConfigure());
        conversationBox.getChildren().add(new HBox(AiChatUiEnum.ROW_SPACING, new Label(text), configureLink));
        scrollToEnd();
    }

    private void setBusy(boolean isBusyNow) {
        isBusy = isBusyNow;
        sendButton.setDisable(isBusyNow);
        stopButton.setDisable(!isBusyNow);
        newConversationButton.setDisable(isBusyNow);
    }

    private void setStatus(String status) {
        statusLabel.setText(status);
    }

    private void scrollToEnd() {
        Platform.runLater(() -> conversationScroll.setVvalue(AiChatUiEnum.SCROLL_END));
    }

    private void closeSessionsInBackground(String sessionKeyPrefix) {
        startDaemon(() -> CloseAiChatSessionsService.getInstance().invoke(CloseAiChatSessionsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.SESSION_KEY_PREFIX, sessionKeyPrefix
        ))), AiChatUiEnum.THREAD_CLOSE);
    }

    private String getNewChatId() {
        return UuidGenerator.getInstance().getUniqueIdWithPrefix(AiChatConfigEnum.SESSION_PREFIX);
    }

    private String getFormattedCount(int count) {
        return String.format(AiChatUiEnum.COUNT_FORMAT, count);
    }
}
