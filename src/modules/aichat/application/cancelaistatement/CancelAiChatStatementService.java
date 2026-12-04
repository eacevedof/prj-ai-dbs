package modules.aichat.application.cancelaistatement;

import java.sql.SQLException;

import modules.shared.domain.Primitives;

import modules.query.infrastructure.components.RunningStatementsComponent;

import modules.aichat.domain.enums.AiChatKeyEnum;

/**
 * "Parar" del chat con IA: pide al servidor que corte la sentencia SQL que la herramienta tiene en marcha en esa sesion.
 * La ventana lo llama desde un hilo aparte, porque el KILL QUERY abre otra conexion.
 */
public final class CancelAiChatStatementService {

    private final RunningStatementsComponent runningStatementsComponent;

    private CancelAiChatStatementService() {
        this.runningStatementsComponent = RunningStatementsComponent.getInstance();
    }

    public static CancelAiChatStatementService getInstance() {
        return new CancelAiChatStatementService();
    }

    /**
     * @throws SQLException si el servidor no acepta cancelar (sube hasta el controller)
     */
    public CancelAiChatStatementResultDto invoke(CancelAiChatStatementDto cancelAiChatStatementDto) throws SQLException {
        boolean isCancelled = runningStatementsComponent.cancel(cancelAiChatStatementDto.getSessionKey());
        return CancelAiChatStatementResultDto.fromPrimitives(Primitives.of(AiChatKeyEnum.IS_CANCELLED, isCancelled));
    }
}
