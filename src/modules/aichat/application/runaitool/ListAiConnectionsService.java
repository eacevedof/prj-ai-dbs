package modules.aichat.application.runaitool;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.domain.enums.AiToolHeaderEnum;

/**
 * list_connections: las conexiones que el usuario ha dejado marcadas (id, nombre, motor, produccion y BD por defecto).
 * Claves que usa de GetConnectionResultDto.getConnection(): las de {@link ConnectionsKeyEnum} CONNECTION_UUID,
 * CONNECTION_NAME, IS_PRODUCTION y DATABASE_NAME (el motor sale de TargetSessionFactory.getDbEngine, no de DB_ENGINE,
 * paso 86).
 */
public final class ListAiConnectionsService extends AbstractAiToolService {

    private final TargetSessionFactory targetSessionFactory;

    private ListAiConnectionsService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    public static ListAiConnectionsService getInstance() {
        return new ListAiConnectionsService();
    }

    @Override
    protected RunAiToolResultDto getToolResultDto() {
        notifyToolStarted(aiToolSummaryBuilder.getSummary(AiToolEnum.LIST_CONNECTIONS, Map.of()));

        List<List<String>> connectionRows = new ArrayList<>();
        for (String allowedConnectionUuid : runAiToolDto.getAllowedConnectionUuids()) {
            Map<String, Object> allowedConnection = getConnection(allowedConnectionUuid);
            connectionRows.add(getCells(
                allowedConnection.get(ConnectionsKeyEnum.CONNECTION_UUID),
                allowedConnection.get(ConnectionsKeyEnum.CONNECTION_NAME),
                targetSessionFactory.getDbEngine(allowedConnectionUuid),
                allowedConnection.get(ConnectionsKeyEnum.IS_PRODUCTION),
                allowedConnection.get(ConnectionsKeyEnum.DATABASE_NAME)
            ));
        }
        String connectionsText = aiToolResultFormatter.getTableAsText(
            List.of(AiToolHeaderEnum.ID, AiToolHeaderEnum.NAME, AiToolHeaderEnum.ENGINE, AiToolHeaderEnum.PRODUCTION, AiToolHeaderEnum.DEFAULT_DATABASE),
            connectionRows
        );
        return getOkResultDto(connectionsText, "", __(AiChatMessageEnum.SUMMARY_CONNECTIONS));
    }
}
