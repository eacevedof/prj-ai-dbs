package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiSessionReadOnlyDetector;
import modules.aichat.domain.services.ReadOnlySqlGuard;

/**
 * run_sql: una sola sentencia. Si el guard ve que es lectura segura, va en la sesion de solo lectura. Si no, es
 * escritura: donde el servidor no puede mantener la sesion en solo lectura (SQL Server, tunel HTTP) se rechaza salvo que
 * Configurar IA lo permita; si se permite, se lanza solo con permiso (check "Escritura IA", un permiso de la conversacion o el "si" del usuario; en
 * produccion, el "si" siempre), con la sesion en lectura y escritura solo mientras dura. Si el chat se para o se cierra
 * mientras tanto, la sesion no se vuelve a tocar: la ventana ya la esta cerrando y tocarla la abriria de nuevo (la
 * siguiente herramienta la pone en solo lectura antes de usarla).
 * <p>
 * Claves que usa de ExecuteQueryResultDto.getResults(): las de {@link QueryKeyEnum} COLUMN_NAMES, ROWS, IS_TRUNCATED,
 * HAS_RESULT_SET, AFFECTED_ROWS y ERROR_MESSAGE. Un ERROR_MESSAGE vuelve al modelo como "ERROR: ...".
 */
public final class RunAiSqlService extends AbstractAiSqlToolService {

    private RunAiSqlService() {
    }

    public static RunAiSqlService getInstance() {
        return new RunAiSqlService();
    }

    @Override
    protected RunAiToolResultDto getSqlToolResultDto() throws SQLException {
        String sql = getArgument(AiChatKeyEnum.SQL);
        ReadOnlySqlGuard readOnlySqlGuard = ReadOnlySqlGuard.getInstance(dbEngine);
        readOnlySqlGuard.failIfNotOneStatement(sql);
        if (readOnlySqlGuard.isReadOnly(sql)) {
            return executeSql(sql);
        }

        String writeTarget = getWriteTarget();
        if (!runAiToolDto.isWriteWithoutSessionGuard() && !AiSessionReadOnlyDetector.getInstance().isEnforced(connection, dbEngine)) {
            return getFailedResultDto(__(AiChatMessageEnum.WRITE_NOT_GUARDED_X, writeTarget), connectionName, sql);
        }
        if (!requestWriteApproval(sql)) {
            return getFailedResultDto(__(AiChatMessageEnum.WRITE_DENIED_X, writeTarget), connectionName, sql);
        }
        aiSessionWriterJdbcRepository.setSessionReadWrite(connectionUuid, sessionKey);
        try {
            return executeSql(sql);
        }
        finally {
            if (!aiChatProgressTracker.isCancelled(runAiToolDto.getChatId())) {
                aiSessionWriterJdbcRepository.setSessionReadOnly(connectionUuid, sessionKey);
            }
        }
    }

    /**
     * Las escrituras van confirmadas: en produccion ya ha dicho que si el usuario en el dialogo del chat.
     */
    @SuppressWarnings("unchecked")
    private RunAiToolResultDto executeSql(String sql) {
        int maxRows = runAiToolDto.getMaxRows();
        String chatId = runAiToolDto.getChatId();
        aiChatProgressTracker.setRunningSessionKey(chatId, sessionKey);
        List<Map<String, Object>> statementResults;
        try {
            statementResults = ExecuteQueryService.getInstance().invoke(ExecuteQueryDto.fromPrimitives(Primitives.of(
                AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
                AiChatKeyEnum.SESSION_KEY, sessionKey,
                AiChatKeyEnum.DATABASE_NAME, databaseName,
                AiChatKeyEnum.SQL_QUERY, sql,
                AiChatKeyEnum.MAX_ROWS, maxRows,
                AiChatKeyEnum.IS_CONFIRMED, true
            ))).getResults();
        }
        finally {
            aiChatProgressTracker.clearRunningSessionKey(chatId);
        }

        for (Map<String, Object> statementResult : statementResults) {
            Object errorMessage = statementResult.get(QueryKeyEnum.ERROR_MESSAGE);
            if (errorMessage != null) {
                return getFailedResultDto(String.valueOf(errorMessage), connectionName, sql);
            }
        }
        if (statementResults.isEmpty()) {
            return getFailedResultDto(__(AiChatMessageEnum.NO_RESULT), connectionName, sql);
        }

        Map<String, Object> firstStatementResult = statementResults.getFirst();
        if (!Primitives.getBool(firstStatementResult.get(QueryKeyEnum.HAS_RESULT_SET))) {
            return getOkResultDto(
                __(AiChatMessageEnum.ROWS_AFFECTED_X, Primitives.getInt(firstStatementResult.get(QueryKeyEnum.AFFECTED_ROWS))), connectionName, sql
            );
        }
        List<String> columnNames = (List<String>) firstStatementResult.get(QueryKeyEnum.COLUMN_NAMES);
        List<List<String>> resultRows = (List<List<String>>) firstStatementResult.get(QueryKeyEnum.ROWS);
        if (Boolean.TRUE.equals(firstStatementResult.get(QueryKeyEnum.IS_TRUNCATED))) {
            return getOkResultDto(aiToolResultFormatter.getCappedTableAsText(columnNames, resultRows, maxRows), connectionName, sql);
        }
        return getOkResultDto(aiToolResultFormatter.getTableAsText(columnNames, resultRows), connectionName, sql);
    }
}
