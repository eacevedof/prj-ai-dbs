package modules.aichat.application.runaitool;

import java.sql.SQLException;

import static core.config.Global.__;

import modules.connections.domain.enums.DbEngineEnum;

import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.infrastructure.repositories.AiSessionWriterJdbcRepository;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Lo comun de las herramientas que van contra una conexion SQL (list_databases, list_tables, describe_table, run_sql):
 * comprobar que la conexion es SQL y poner la sesion del chat en solo lectura antes de usarla. Cada herramienta pone
 * solo lo suyo en {@link #getSqlToolResultDto()}. El resto (argumentos, conexion permitida, permiso de escritura) es
 * de {@link AbstractAiEngineToolService}.
 */
abstract class AbstractAiSqlToolService extends AbstractAiEngineToolService {

    protected final AiSessionWriterJdbcRepository aiSessionWriterJdbcRepository;

    protected AbstractAiSqlToolService() {
        this.aiSessionWriterJdbcRepository = AiSessionWriterJdbcRepository.getInstance();
    }

    @Override
    protected void failIfEngineNotSupported(String toolName) {
        if (!DbEngineEnum.isSql(dbEngine)) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.TOOL_NEEDS_SQL_X, toolName));
        }
    }

    @Override
    protected void prepareSession() throws SQLException {
        aiSessionWriterJdbcRepository.setSessionReadOnly(connectionUuid, sessionKey);
    }

    @Override
    protected RunAiToolResultDto getEngineToolResultDto() throws SQLException {
        return getSqlToolResultDto();
    }

    protected abstract RunAiToolResultDto getSqlToolResultDto() throws SQLException;
}
