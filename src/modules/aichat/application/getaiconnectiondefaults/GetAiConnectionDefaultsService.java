package modules.aichat.application.getaiconnectiondefaults;

import java.util.Map;

import modules.shared.domain.Primitives;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.application.getconnection.GetConnectionDto;
import modules.connections.application.getconnection.GetConnectionService;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.services.AiLocalConnectionDetector;

/**
 * Como entra una conexion abierta en la lista del chat: marcada, salvo las de produccion, y con "Escritura IA" marcado
 * solo en las locales (en produccion la IA pregunta siempre, con o sin el check).
 */
public final class GetAiConnectionDefaultsService {

    private final TargetSessionFactory targetSessionFactory;
    private final GetConnectionService getConnectionService;
    private final AiLocalConnectionDetector aiLocalConnectionDetector;

    private GetAiConnectionDefaultsService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.getConnectionService = GetConnectionService.getInstance();
        this.aiLocalConnectionDetector = AiLocalConnectionDetector.getInstance();
    }

    public static GetAiConnectionDefaultsService getInstance() {
        return new GetAiConnectionDefaultsService();
    }

    public GetAiConnectionDefaultsResultDto invoke(GetAiConnectionDefaultsDto getAiConnectionDefaultsDto) {
        String connectionUuid = getAiConnectionDefaultsDto.getConnectionUuid();
        Map<String, Object> connection = getConnectionService.invoke(GetConnectionDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid
        ))).getConnection();
        boolean isProduction = Primitives.getBool(connection.get(ConnectionsKeyEnum.IS_PRODUCTION));
        String dbEngine = targetSessionFactory.getDbEngine(connectionUuid);

        return GetAiConnectionDefaultsResultDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_NAME, String.valueOf(connection.get(ConnectionsKeyEnum.CONNECTION_NAME)),
            AiChatKeyEnum.DB_ENGINE, dbEngine,
            AiChatKeyEnum.IS_PRODUCTION, isProduction,
            AiChatKeyEnum.IS_SELECTED, !isProduction,
            AiChatKeyEnum.IS_AI_WRITE, aiLocalConnectionDetector.isLocal(connection, dbEngine)
        ));
    }
}
