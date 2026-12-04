package modules.aichat.application.closeaichatsessions;

import modules.shared.domain.Primitives;

import modules.connections.infrastructure.factories.MongoSessionFactory;
import modules.connections.infrastructure.factories.RedisSessionFactory;
import modules.connections.infrastructure.factories.TargetSessionFactory;

/**
 * Cierra las sesiones que una conversacion del chat con IA abrio contra las conexiones, sean SQL, Redis o MongoDB (nueva
 * conversacion o cierre de la ventana). Cerrar una sesion es lento (puede haber un tunel), asi que la ventana lo llama
 * desde un hilo aparte.
 */
public final class CloseAiChatSessionsService {

    private final TargetSessionFactory targetSessionFactory;
    private final RedisSessionFactory redisSessionFactory;
    private final MongoSessionFactory mongoSessionFactory;

    private CloseAiChatSessionsService() {
        this.targetSessionFactory = TargetSessionFactory.getInstance();
        this.redisSessionFactory = RedisSessionFactory.getInstance();
        this.mongoSessionFactory = MongoSessionFactory.getInstance();
    }

    public static CloseAiChatSessionsService getInstance() {
        return new CloseAiChatSessionsService();
    }

    public CloseAiChatSessionsResultDto invoke(CloseAiChatSessionsDto closeAiChatSessionsDto) {
        String sessionKeyPrefix = closeAiChatSessionsDto.getSessionKeyPrefix();
        targetSessionFactory.closeSessions(sessionKeyPrefix);
        redisSessionFactory.closeSessions(sessionKeyPrefix);
        mongoSessionFactory.closeSessions(sessionKeyPrefix);
        return CloseAiChatSessionsResultDto.fromPrimitives(Primitives.of());
    }
}
