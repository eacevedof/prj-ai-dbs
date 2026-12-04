package modules.aichat.application.runaitool;

import java.util.regex.Pattern;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;

import modules.redis.application.executecommand.ExecuteRedisCommandDto;
import modules.redis.application.executecommand.ExecuteRedisCommandResultDto;
import modules.redis.application.executecommand.ExecuteRedisCommandService;

import modules.mongo.application.executecommand.ExecuteMongoCommandDto;
import modules.mongo.application.executecommand.ExecuteMongoCommandResultDto;
import modules.mongo.application.executecommand.ExecuteMongoCommandService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.services.AiSessionReadOnlyDetector;
import modules.aichat.domain.services.ReadOnlyCommandGuard;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * run_command: una orden de la consola de Redis (como en redis-cli) o de MongoDB (mongosh). El mismo flujo que run_sql: si
 * {@link ReadOnlyCommandGuard} ve que es lectura, se lanza; si no, es escritura. Ni Redis ni MongoDB tienen sesion de
 * solo lectura, asi que una escritura se rechaza salvo que Configurar IA lo permita; si se permite, va con permiso
 * (check "Escritura IA", un permiso de la conversacion o el "si" del usuario; en produccion, el "si" siempre). La orden
 * ya va confirmada: el aviso de produccion de las consolas lo sustituye el del chat.
 */
public final class RunAiCommandService extends AbstractAiEngineToolService {

    private static final Pattern REDIS_DATABASE_PATTERN = Pattern.compile(AiChatConfigEnum.REDIS_DATABASE_REGEX);

    private RunAiCommandService() {
    }

    public static RunAiCommandService getInstance() {
        return new RunAiCommandService();
    }

    @Override
    protected void failIfEngineNotSupported(String toolName) {
        if (!DbEngineEnum.REDIS.equals(dbEngine) && !DbEngineEnum.MONGODB.equals(dbEngine)) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.TOOL_NEEDS_COMMAND_ENGINE_X, toolName));
        }
    }

    @Override
    protected RunAiToolResultDto getEngineToolResultDto() {
        String command = getArgument(AiChatKeyEnum.COMMAND);
        if (command.isEmpty()) {
            throw AiChatException.badRequestCustom(__(AiChatMessageEnum.EMPTY_COMMAND));
        }
        if (DbEngineEnum.REDIS.equals(dbEngine) && !databaseName.isEmpty() && !REDIS_DATABASE_PATTERN.matcher(databaseName).matches()) {
            return getFailedResultDto(__(AiChatMessageEnum.INVALID_REDIS_DATABASE_X, databaseName), connectionName, command);
        }
        if (ReadOnlyCommandGuard.getInstance(dbEngine).isReadOnly(command)) {
            return executeCommand(command);
        }

        if (!runAiToolDto.isWriteWithoutSessionGuard() && !AiSessionReadOnlyDetector.getInstance().isEnforced(connection, dbEngine)) {
            return getFailedResultDto(__(AiChatMessageEnum.WRITE_NOT_GUARDED_X, getWriteTarget()), connectionName, command);
        }
        if (!requestWriteApproval(command)) {
            return getFailedResultDto(__(AiChatMessageEnum.WRITE_DENIED_X, getWriteTarget()), connectionName, command);
        }
        return executeCommand(command);
    }

    private RunAiToolResultDto executeCommand(String command) {
        String chatId = runAiToolDto.getChatId();
        String output;
        boolean isError;
        aiChatProgressTracker.setRunningSessionKey(chatId, sessionKey);
        try {
            if (DbEngineEnum.REDIS.equals(dbEngine)) {
                ExecuteRedisCommandResultDto redisResultDto = executeRedisCommand(command);
                output = redisResultDto.getOutput();
                isError = redisResultDto.isError();
            }
            else {
                ExecuteMongoCommandResultDto mongoResultDto = executeMongoCommand(command);
                output = mongoResultDto.getOutput();
                isError = mongoResultDto.isError();
            }
        }
        finally {
            aiChatProgressTracker.clearRunningSessionKey(chatId);
        }

        if (output.length() > AiChatConfigEnum.MAX_COMMAND_OUTPUT_CHARS) {
            output = output.substring(0, AiChatConfigEnum.MAX_COMMAND_OUTPUT_CHARS) + __(AiChatMessageEnum.OUTPUT_TRUNCATED_X, AiChatConfigEnum.MAX_COMMAND_OUTPUT_CHARS);
        }
        return isError ? getFailedResultDto(output, connectionName, command) : getOkResultDto(output, connectionName, command);
    }

    /**
     * La sesion del chat es la misma en toda la conversacion: antes de la orden pasa con SELECT a la BD elegida (o a la
     * de la conexion, o a la 0), para que no corra en la que dejo la orden anterior. Si el SELECT falla, ese es el
     * resultado y la orden no se lanza.
     */
    private ExecuteRedisCommandResultDto executeRedisCommand(String command) {
        ExecuteRedisCommandService executeRedisCommandService = ExecuteRedisCommandService.getInstance();
        ExecuteRedisCommandResultDto selectResultDto = executeRedisCommandService.invoke(
            getRedisDto(AiChatConfigEnum.REDIS_SELECT_PREFIX + getRedisDatabase())
        );
        if (selectResultDto.isError()) return selectResultDto;

        return executeRedisCommandService.invoke(getRedisDto(command));
    }

    private String getRedisDatabase() {
        if (!databaseName.isEmpty()) return databaseName;

        String defaultDatabase = Primitives.getTrimmedString(connection.get(ConnectionsKeyEnum.DATABASE_NAME));
        return REDIS_DATABASE_PATTERN.matcher(defaultDatabase).matches() ? defaultDatabase : AiChatConfigEnum.REDIS_DEFAULT_DATABASE;
    }

    private ExecuteRedisCommandDto getRedisDto(String commandLine) {
        return ExecuteRedisCommandDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey,
            AiChatKeyEnum.COMMAND_LINE, commandLine,
            AiChatKeyEnum.IS_CONFIRMED, true
        ));
    }

    private ExecuteMongoCommandResultDto executeMongoCommand(String command) {
        Object defaultDatabase = connection.get(ConnectionsKeyEnum.DATABASE_NAME);
        String commandDatabase = databaseName.isEmpty() && defaultDatabase != null ? String.valueOf(defaultDatabase) : databaseName;
        return ExecuteMongoCommandService.getInstance().invoke(ExecuteMongoCommandDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey,
            AiChatKeyEnum.DATABASE_NAME, commandDatabase,
            AiChatKeyEnum.COMMAND_LINE, command,
            AiChatKeyEnum.IS_CONFIRMED, true
        )));
    }
}
