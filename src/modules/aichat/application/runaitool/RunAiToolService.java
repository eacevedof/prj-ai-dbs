package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.Map;

import static core.config.Global.__;

import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Elige la herramienta que pidio el modelo y le pasa la peticion; cada herramienta es su propio servicio
 * (ListAiConnectionsService, ListAiDatabasesService, ListAiTablesService, DescribeAiTableService, RunAiSqlService y RunAiCommandService, todas
 * con RunAiToolDto y RunAiToolResultDto como contrato). Avisa a la ventana de que arranca (con el resumen de lo que pide)
 * y devuelve el texto que vuelve al modelo y el resumen que ve el usuario.
 *
 * No captura nada: un error de la herramienta (negocio o infraestructura) sube hasta el controller del chat, que enseña
 * el de negocio, avisa del de infraestructura y lo registra en errors.log (decision de Eduardo, 2026-12-03).
 */
public final class RunAiToolService extends AbstractAiToolService {

    private final Map<String, AiToolService> aiToolServiceByToolName;

    private RunAiToolService() {
        this.aiToolServiceByToolName = Map.of(
            AiToolEnum.LIST_CONNECTIONS, ListAiConnectionsService.getInstance(),
            AiToolEnum.LIST_DATABASES, ListAiDatabasesService.getInstance(),
            AiToolEnum.LIST_TABLES, ListAiTablesService.getInstance(),
            AiToolEnum.DESCRIBE_TABLE, DescribeAiTableService.getInstance(),
            AiToolEnum.RUN_SQL, RunAiSqlService.getInstance(),
            AiToolEnum.RUN_COMMAND, RunAiCommandService.getInstance()
        );
    }

    public static RunAiToolService getInstance() {
        return new RunAiToolService();
    }

    @Override
    protected RunAiToolResultDto getToolResultDto() throws SQLException {
        AiToolService aiToolService = aiToolServiceByToolName.get(runAiToolDto.getToolName());
        if (aiToolService == null) {
            notifyToolStarted(runAiToolDto.getToolName());
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.UNKNOWN_TOOL_X, runAiToolDto.getToolName()));
        }
        return aiToolService.invoke(runAiToolDto);
    }
}
