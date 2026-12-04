package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import modules.connections.application.getconnection.GetConnectionDto;
import modules.connections.application.getconnection.GetConnectionService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.services.AiToolResultFormatter;
import modules.aichat.domain.services.AiToolSummaryBuilder;
import modules.aichat.infrastructure.components.AiChatProgressTracker;

/**
 * Lo comun de las herramientas: avisar a la ventana de que arranca, y construir el resultado que vuelve al modelo (con
 * isError si la herramienta lo devuelve como contenido, p. ej. una escritura denegada). Un error de verdad no se captura: sube al controller.
 */
abstract class AbstractAiToolService implements AiToolService {

    protected final AiChatProgressTracker aiChatProgressTracker;
    protected final AiToolResultFormatter aiToolResultFormatter;
    protected final AiToolSummaryBuilder aiToolSummaryBuilder;
    protected RunAiToolDto runAiToolDto;

    protected AbstractAiToolService() {
        this.aiChatProgressTracker = AiChatProgressTracker.getInstance();
        this.aiToolResultFormatter = AiToolResultFormatter.getInstance();
        this.aiToolSummaryBuilder = AiToolSummaryBuilder.getInstance();
    }

    @Override
    public RunAiToolResultDto invoke(RunAiToolDto runAiToolDto) throws SQLException {
        this.runAiToolDto = runAiToolDto;
        return getToolResultDto();
    }

    protected abstract RunAiToolResultDto getToolResultDto() throws SQLException;

    protected void notifyToolStarted(String summary) {
        aiChatProgressTracker.notifyToolStarted(runAiToolDto.getChatId(), runAiToolDto.getToolName(), summary);
    }

    protected Map<String, Object> getConnection(String connectionUuid) {
        return GetConnectionService.getInstance().invoke(GetConnectionDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid
        ))).getConnection();
    }

    protected List<String> getCells(Object... values) {
        List<String> cells = new ArrayList<>();
        Arrays.stream(values).map(value -> value == null ? null : String.valueOf(value)).forEach(cells::add);
        return cells;
    }

    protected RunAiToolResultDto getFailedResultDto(String message, String failedConnectionName, String summary) {
        return RunAiToolResultDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONTENT, AiChatConfigEnum.TOOL_ERROR_PREFIX + message,
            AiChatKeyEnum.CONNECTION_NAME, failedConnectionName,
            AiChatKeyEnum.SUMMARY, summary,
            AiChatKeyEnum.IS_ERROR, true
        ));
    }

    protected RunAiToolResultDto getOkResultDto(String content, String okConnectionName, String summary) {
        return RunAiToolResultDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONTENT, content,
            AiChatKeyEnum.CONNECTION_NAME, okConnectionName,
            AiChatKeyEnum.SUMMARY, summary
        ));
    }
}
