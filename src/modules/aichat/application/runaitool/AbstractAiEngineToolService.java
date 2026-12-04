package modules.aichat.application.runaitool;

import java.sql.SQLException;
import java.util.Map;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;
import modules.shared.infrastructure.components.json.JsonCoder;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * Lo comun de las herramientas que van contra una conexion concreta (SQL, Redis o MongoDB): leer los argumentos JSON,
 * comprobar que la conexion esta permitida y es de un motor que la herramienta acepte, y pedir permiso para escribir
 * (check "Escritura IA", permiso de la conversacion o el "si" del usuario; en produccion, el "si" siempre). Cada familia
 * de motores pone su comprobacion de motor y su preparacion de sesion; cada herramienta, solo lo suyo.
 * <p>
 * No captura nada: unos argumentos que no son un objeto JSON, una conexion no permitida o un SQLException suben al
 * controller (decision de Eduardo, 2026-12-03).
 */
abstract class AbstractAiEngineToolService extends AbstractAiToolService {

    protected final JsonCoder jsonCoder;
    protected final TargetSessionFactory targetSessionFactory;
    protected Map<String, Object> toolArguments;
    protected Map<String, Object> connection;
    protected String connectionUuid;
    protected String connectionName;
    protected String dbEngine;
    protected String sessionKey;
    protected String databaseName;

    protected AbstractAiEngineToolService() {
        this.jsonCoder = JsonCoder.getInstance();
        this.targetSessionFactory = TargetSessionFactory.getInstance();
    }

    @Override
    protected RunAiToolResultDto getToolResultDto() throws SQLException {
        String toolName = runAiToolDto.getToolName();
        if (!jsonCoder.isObject(runAiToolDto.getArgumentsJson())) {
            notifyToolStarted(toolName);
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.INVALID_JSON_ARGUMENTS));
        }
        toolArguments = jsonCoder.getDecodedObject(runAiToolDto.getArgumentsJson());
        notifyToolStarted(aiToolSummaryBuilder.getSummary(toolName, toolArguments));

        connectionUuid = getArgument(AiChatKeyEnum.CONNECTION_ID);
        if (!runAiToolDto.getAllowedConnectionUuids().contains(connectionUuid)) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.CONNECTION_NOT_ALLOWED_X, connectionUuid));
        }
        dbEngine = targetSessionFactory.getDbEngine(connectionUuid);
        failIfEngineNotSupported(toolName);

        sessionKey = runAiToolDto.getChatId() + SessionKeyEnum.SEPARATOR + connectionUuid;
        prepareSession();
        connection = getConnection(connectionUuid);
        connectionName = String.valueOf(connection.get(ConnectionsKeyEnum.CONNECTION_NAME));
        databaseName = getArgument(AiChatKeyEnum.DATABASE);

        return getEngineToolResultDto();
    }

    /**
     * @throws AiChatException (400) si el motor de la conexion no es de los que acepta la herramienta
     */
    protected abstract void failIfEngineNotSupported(String toolName);

    /**
     * Antes de usar la sesion: la SQL la pone en solo lectura. Por defecto, nada.
     */
    protected void prepareSession() throws SQLException {
    }

    protected abstract RunAiToolResultDto getEngineToolResultDto() throws SQLException;

    protected String getArgument(String argumentName) {
        return Primitives.getUntrimmedString(toolArguments.get(argumentName));
    }

    /**
     * El destino de una escritura para los mensajes: la conexion y, si la herramienta dice cual, la BD.
     */
    protected String getWriteTarget() {
        return databaseName.isEmpty() ? connectionName : connectionName + AiChatConfigEnum.QUALIFIED_NAME_SEPARATOR + databaseName;
    }

    /**
     * Produccion: se pregunta siempre y solo vale "esta vez". Con el check "Escritura IA" o un permiso de la
     * conversacion para esa BD: sin preguntar. Si no: se pregunta, y "toda la conversacion" deja el permiso guardado.
     * @param statement la sentencia SQL o la orden de Redis/MongoDB que se va a lanzar
     */
    protected boolean requestWriteApproval(String statement) {
        String chatId = runAiToolDto.getChatId();
        boolean isProduction = Primitives.getBool(connection.get(ConnectionsKeyEnum.IS_PRODUCTION));
        if (!isProduction) {
            if (runAiToolDto.getWriteConnectionUuids().contains(connectionUuid)) return true;
            if (aiChatProgressTracker.hasWriteGrant(chatId, connectionUuid, databaseName)) return true;
        }

        Object defaultDatabase = connection.get(ConnectionsKeyEnum.DATABASE_NAME);
        String approval = aiChatProgressTracker.requestWriteApproval(chatId, Primitives.of(
            AiChatKeyEnum.CONNECTION_NAME, connectionName,
            AiChatKeyEnum.DATABASE_NAME, databaseName.isEmpty() && defaultDatabase != null ? String.valueOf(defaultDatabase) : databaseName,
            AiChatKeyEnum.SQL_QUERY, statement,
            AiChatKeyEnum.IS_PRODUCTION, isProduction
        ));
        if (AiChatConfigEnum.WRITE_CONVERSATION.equals(approval) && !isProduction) {
            aiChatProgressTracker.addWriteGrant(chatId, connectionUuid, databaseName);
        }
        return AiChatConfigEnum.WRITE_ONCE.equals(approval) || AiChatConfigEnum.WRITE_CONVERSATION.equals(approval);
    }
}
