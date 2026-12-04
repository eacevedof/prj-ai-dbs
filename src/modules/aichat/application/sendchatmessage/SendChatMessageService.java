package modules.aichat.application.sendchatmessage;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.getconnection.GetConnectionDto;
import modules.connections.application.getconnection.GetConnectionService;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiSystemPromptBuilder;
import modules.aichat.domain.services.AiToolsSchemaBuilder;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.runaitool.RunAiToolDto;
import modules.aichat.application.runaitool.RunAiToolResultDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.runaitool.RunAiToolService;
import modules.aichat.infrastructure.components.AiChatProgressTracker;
import modules.aichat.infrastructure.repositories.OpenAiReaderHttpRepository;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Una pregunta del chat (fase 2): el bucle modelo -> herramientas -> modelo, hasta que el modelo responde sin pedir
 * herramientas o se agotan los pasos ({@link AiChatConfigEnum#MAX_TOOL_ROUNDS}). Hace red: la UI lo llama fuera del
 * hilo de JavaFX.
 * <p>
 * Excepcion documentada (paso 55): los errores de herramienta no salen de aqui, vuelven al modelo como texto
 * (RunAiToolService). Los errores de la API de OpenAI (AiChatException del repositorio HTTP) sí suben al controller.
 * Parar (AiChatProgressTracker.cancel) se mira antes y despues de cada llamada: lo que llega tarde se descarta.
 */
public final class SendChatMessageService {

    private final AiChatProgressTracker aiChatProgressTracker;
    private final TargetSessionFactory targetSessionFactory;
    private final OpenAiReaderHttpRepository openAiReaderHttpRepository;
    private final AiSystemPromptBuilder aiSystemPromptBuilder;
    private final AiToolsSchemaBuilder aiToolsSchemaBuilder;
    private SendChatMessageDto sendChatMessageDto;
    private GetAiConfigResultDto getAiConfigResultDto;
    private List<Map<String, Object>> messages;
    private List<Map<String, Object>> toolSteps;
    private int promptTokens;
    private int completionTokens;

    private SendChatMessageService() {
        this.aiChatProgressTracker = AiChatProgressTracker.getInstance();
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.openAiReaderHttpRepository = OpenAiReaderHttpRepository.getInstance();
        this.aiSystemPromptBuilder = AiSystemPromptBuilder.getInstance();
        this.aiToolsSchemaBuilder = AiToolsSchemaBuilder.getInstance();
    }

    public static SendChatMessageService getInstance() {
        return new SendChatMessageService();
    }

    /**
     * @throws AiChatException si falta algo para preguntar, o si la API de OpenAI falla (el controller lo enseña)
     */
    public SendChatMessageResultDto invoke(SendChatMessageDto sendChatMessageDto) throws IOException, InterruptedException, SQLException {
        this.sendChatMessageDto = sendChatMessageDto;
        failIfWrongInput();
        tryToLoadAiConfigOrFail();
        failIfNoDataConsent();
        try {
            return executeConversation();
        }
        finally {
            aiChatProgressTracker.clearCancelled(sendChatMessageDto.getChatId());
        }
    }

    /**
     * @throws AiChatException
     */
    private void failIfWrongInput() {
        if (sendChatMessageDto.getChatId().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.FIELD_IS_REQUIRED_X, AiChatKeyEnum.CHAT_ID));
        }
        if (sendChatMessageDto.getUserText().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.FIELD_IS_REQUIRED_X, AiChatKeyEnum.USER_TEXT));
        }
        if (sendChatMessageDto.getAllowedConnectionUuids().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.NO_CONNECTION_ALLOWED));
        }
    }

    /**
     * @throws AiChatException si no hay API key o modelo configurados
     */
    private void tryToLoadAiConfigOrFail() {
        getAiConfigResultDto = GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
        if (getAiConfigResultDto.getApiKey().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.MISSING_API_KEY));
        }
        if (getAiConfigResultDto.getModel().isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.MISSING_MODEL));
        }
    }

    /**
     * Sin el consentimiento de envio de datos no se manda nada al proveedor, venga de la ventana que venga.
     * @throws AiChatException si el usuario no ha aceptado enviar sus datos
     */
    private void failIfNoDataConsent() {
        if (!getAiConfigResultDto.isDataConsent()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.DATA_CONSENT_REQUIRED));
        }
    }

    private SendChatMessageResultDto executeConversation() throws IOException, InterruptedException, SQLException {
        String chatId = sendChatMessageDto.getChatId();
        messages = new ArrayList<>(sendChatMessageDto.getMessages());
        messages.add(Primitives.of(AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_USER, AiChatKeyEnum.CONTENT, sendChatMessageDto.getUserText()));
        toolSteps = new ArrayList<>();

        List<Map<String, Object>> connections = new ArrayList<>();
        List<String> engines = new ArrayList<>();
        for (String connectionUuid : sendChatMessageDto.getAllowedConnectionUuids()) {
            String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
            Map<String, Object> connection = GetConnectionService.getInstance().invoke(GetConnectionDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.CONNECTION_UUID, connectionUuid
            ))).getConnection();
            connections.add(Primitives.merge(connection, Primitives.of(
                ConnectionsKeyEnum.DB_ENGINE, dbEngine,
                AiChatKeyEnum.IS_AI_WRITE, sendChatMessageDto.getWriteConnectionUuids().contains(connectionUuid)
            )));
            engines.add(dbEngine);
        }
        String systemPrompt = aiSystemPromptBuilder.getPrompt(connections, getAiConfigResultDto.getMaxRows());
        List<Map<String, Object>> tools = aiToolsSchemaBuilder.getTools(engines);

        for (int round = 1; round <= AiChatConfigEnum.MAX_TOOL_ROUNDS; round++) {
            if (aiChatProgressTracker.isCancelled(chatId)) {
                return getCancelledResultDto();
            }
            aiChatProgressTracker.notifyThinking(chatId);
            Map<String, Object> chatCompletion = openAiReaderHttpRepository.getChatCompletion(
                getAiConfigResultDto.getBaseUrl(), getAiConfigResultDto.getApiKey(), getAiConfigResultDto.getModel(),
                getRequestMessages(systemPrompt), tools
            );
            if (aiChatProgressTracker.isCancelled(chatId)) {
                return getCancelledResultDto();
            }
            addUsage(chatCompletion);

            Map<String, Object> assistantMessage = getFirstMessage(chatCompletion);
            messages.add(assistantMessage);
            List<Map<String, Object>> toolCalls = tryToGetToolCallsOrFail(assistantMessage);
            if (toolCalls.isEmpty()) {
                return getAnsweredResultDto(Primitives.getTrimmedString(assistantMessage.get(AiChatKeyEnum.CONTENT)));
            }
            runToolCalls(toolCalls);
            if (aiChatProgressTracker.isCancelled(chatId)) {
                return getCancelledResultDto();
            }
        }
        return getAnsweredResultDto(__(AiChatMessageEnum.MAX_STEPS_X, AiChatConfigEnum.MAX_TOOL_ROUNDS));
    }

    /**
     * Cada tool_call necesita su mensaje "tool" antes de la siguiente peticion (gotcha 142): si se para a mitad, las que
     * faltan se completan con un error de cancelado.
     */
    @SuppressWarnings("unchecked")
    private void runToolCalls(List<Map<String, Object>> toolCalls) throws SQLException {
        String chatId = sendChatMessageDto.getChatId();
        for (int index = 0; index < toolCalls.size(); index++) {
            Map<String, Object> toolCall = toolCalls.get(index);
            String toolCallId = Primitives.getUntrimmedString(toolCall.get(AiChatKeyEnum.ID));
            if (aiChatProgressTracker.isCancelled(chatId)) {
                for (int rest = index; rest < toolCalls.size(); rest++) {
                    messages.add(getToolMessage(Primitives.getUntrimmedString(toolCalls.get(rest).get(AiChatKeyEnum.ID)),
                        AiChatConfigEnum.TOOL_ERROR_PREFIX + __(AiChatMessageEnum.CANCELLED)));
                }
                return;
            }

            Map<String, Object> function = (Map<String, Object>) toolCall.get(AiChatKeyEnum.FUNCTION);
            String toolName = Primitives.getTrimmedString(function.get(AiChatKeyEnum.NAME));
            RunAiToolResultDto runAiToolResultDto = RunAiToolService.getInstance().invoke(RunAiToolDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.CHAT_ID, chatId,
                AiChatKeyEnum.TOOL_NAME, toolName,
                AiChatKeyEnum.ARGUMENTS_JSON, function.get(AiChatKeyEnum.ARGUMENTS),
                AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS, sendChatMessageDto.getAllowedConnectionUuids(),
                AiChatKeyEnum.WRITE_CONNECTION_UUIDS, sendChatMessageDto.getWriteConnectionUuids(),
                AiChatKeyEnum.MAX_ROWS, getAiConfigResultDto.getMaxRows(),
                AiChatKeyEnum.IS_WRITE_WITHOUT_SESSION_GUARD, getAiConfigResultDto.isWriteWithoutSessionGuard()
            )));
            aiChatProgressTracker.notifyToolFinished(chatId, runAiToolResultDto.isError());

            messages.add(getToolMessage(toolCallId, runAiToolResultDto.getContent()));
            toolSteps.add(Primitives.of(
                AiChatKeyEnum.TOOL_NAME, toolName,
                AiChatKeyEnum.CONNECTION_NAME, runAiToolResultDto.getConnectionName(),
                AiChatKeyEnum.SUMMARY, runAiToolResultDto.getSummary(),
                AiChatKeyEnum.IS_ERROR, runAiToolResultDto.isError()
            ));
        }
    }

    /**
     * El mensaje de sistema va delante, construido en cada peticion (no se guarda en la conversacion).
     */
    private List<Map<String, Object>> getRequestMessages(String systemPrompt) {
        List<Map<String, Object>> requestMessages = new ArrayList<>();
        requestMessages.add(Primitives.of(AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_SYSTEM, AiChatKeyEnum.CONTENT, systemPrompt));
        requestMessages.addAll(messages);
        return requestMessages;
    }

    /**
     * El repositorio ya ha comprobado que la respuesta trae opciones.
     * @throws AiChatException si la primera opcion no trae mensaje
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> getFirstMessage(Map<String, Object> chatCompletion) {
        List<Map<String, Object>> choices = (List<Map<String, Object>>) chatCompletion.get(AiChatKeyEnum.CHOICES);
        if (!(choices.getFirst().get(AiChatKeyEnum.MESSAGE) instanceof Map<?, ?> firstMessage)) {
            throw AiChatException.withCode(AiChatConfigEnum.CODE_BAD_RESPONSE, __(AiChatMessageEnum.INVALID_API_RESPONSE));
        }
        return (Map<String, Object>) firstMessage;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> tryToGetToolCallsOrFail(Map<String, Object> assistantMessage) {
        if (!(assistantMessage.get(AiChatKeyEnum.TOOL_CALLS) instanceof List<?> toolCalls)) return List.of();

        for (Object toolCall : toolCalls) {
            if (!(toolCall instanceof Map<?, ?> toolCallFields) || !(toolCallFields.get(AiChatKeyEnum.FUNCTION) instanceof Map<?, ?>)) {
                throw AiChatException.withCode(AiChatConfigEnum.CODE_BAD_RESPONSE, __(AiChatMessageEnum.INVALID_TOOL_CALL));
            }
        }
        return (List<Map<String, Object>>) toolCalls;
    }

    private void addUsage(Map<String, Object> chatCompletion) {
        if (!(chatCompletion.get(AiChatKeyEnum.USAGE) instanceof Map<?, ?> usage)) return;
        promptTokens += Primitives.getInt(usage.get(AiChatKeyEnum.USAGE_PROMPT_TOKENS));
        completionTokens += Primitives.getInt(usage.get(AiChatKeyEnum.USAGE_COMPLETION_TOKENS));
    }

    private Map<String, Object> getToolMessage(String toolCallId, String content) {
        return Primitives.of(
            AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_TOOL,
            AiChatKeyEnum.TOOL_CALL_ID, toolCallId,
            AiChatKeyEnum.CONTENT, content
        );
    }

    private SendChatMessageResultDto getAnsweredResultDto(String answer) {
        return SendChatMessageResultDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.MESSAGES, messages,
            AiChatKeyEnum.ANSWER, answer,
            AiChatKeyEnum.TOOL_STEPS, toolSteps,
            AiChatKeyEnum.PROMPT_TOKENS, promptTokens,
            AiChatKeyEnum.COMPLETION_TOKENS, completionTokens
        ));
    }

    private SendChatMessageResultDto getCancelledResultDto() {
        return SendChatMessageResultDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.MESSAGES, messages,
            AiChatKeyEnum.TOOL_STEPS, toolSteps,
            AiChatKeyEnum.PROMPT_TOKENS, promptTokens,
            AiChatKeyEnum.COMPLETION_TOKENS, completionTokens,
            AiChatKeyEnum.IS_CANCELLED, true
        ));
    }
}
