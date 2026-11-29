package modules.mongo.application.executecommand;

import java.util.concurrent.TimeUnit;

import com.mongodb.MongoException;
import com.mongodb.MongoSocketException;
import com.mongodb.MongoTimeoutException;

import org.bson.json.JsonParseException;

import modules.shared.domain.enums.SharedConfigEnum;
import modules.shared.domain.Primitives;

import static core.config.Global.__;

import modules.connections.domain.entities.ConnectionEntity;
import modules.connections.infrastructure.repositories.ConnectionsReaderSqliteRepository;

import modules.mongo.domain.enums.MongoConfigEnum;
import modules.mongo.domain.enums.MongoMessageEnum;
import modules.mongo.domain.enums.MongoShellCommandTypeEnum;
import modules.mongo.domain.enums.MongoShellMethodEnum;
import modules.mongo.domain.entities.MongoShellCommandEntity;
import modules.mongo.domain.services.MongoDangerousCommandDetector;
import modules.mongo.domain.services.MongoShellParser;
import modules.mongo.domain.services.MongoShellResultFormatter;
import modules.mongo.infrastructure.factories.MongoRepositoryFactory;
import modules.mongo.infrastructure.repositories.AbstractMongoShellRepository;
import modules.mongo.domain.exceptions.MongoModuleException;

/**
 * Una orden de la consola de MongoDB (subconjunto de mongosh, ver MongoShellParser). Un error del servidor o de
 * sintaxis vuelve como resultado "(error) ...", no como excepcion; un metodo de coleccion no soportado sale como 400.
 * En produccion, lo destructivo (deleteMany, drop, dropDatabase...) pide confirmacion (428). El texto del resultado lo
 * pone MongoShellResultFormatter con los datos del repositorio.
 */
public final class ExecuteMongoCommandService {

    private final ConnectionsReaderSqliteRepository connectionsReaderSqliteRepository;
    private final MongoShellParser mongoShellParser;
    private final MongoDangerousCommandDetector mongoDangerousCommandDetector;
    private final MongoShellResultFormatter mongoShellResultFormatter;
    private final MongoRepositoryFactory mongoRepositoryFactory;
    private ExecuteMongoCommandDto executeMongoCommandDto;

    private ExecuteMongoCommandService() {
        this.connectionsReaderSqliteRepository = ConnectionsReaderSqliteRepository.getInstance();
        this.mongoShellParser = MongoShellParser.getInstance();
        this.mongoDangerousCommandDetector = MongoDangerousCommandDetector.getInstance();
        this.mongoShellResultFormatter = MongoShellResultFormatter.getInstance();
        this.mongoRepositoryFactory = MongoRepositoryFactory.getInstance();
    }

    public static ExecuteMongoCommandService getInstance() {
        return new ExecuteMongoCommandService();
    }

    /**
     * @throws MongoModuleException
     * @throws modules.connections.domain.exceptions.ConnectionsException
     */
    public ExecuteMongoCommandResultDto invoke(ExecuteMongoCommandDto executeMongoCommandDto) {
        this.executeMongoCommandDto = executeMongoCommandDto;
        failIfWrongInput();

        String databaseName = executeMongoCommandDto.getDatabaseName().isEmpty() ? MongoConfigEnum.DEFAULT_CONSOLE_DATABASE : executeMongoCommandDto.getDatabaseName();
        MongoShellCommandEntity command;
        try {
            command = mongoShellParser.getCommand(executeMongoCommandDto.getCommandLine());
        }
        catch (IllegalArgumentException e) {
            return getErrorResult(__(MongoMessageEnum.UNKNOWN_COMMAND_X, e.getMessage()), databaseName, 0);
        }
        if (MongoShellCommandTypeEnum.USE.equals(command.getType())) {
            return getOkResult(MongoConfigEnum.SWITCHED_TO_DB_PREFIX + command.getName(), command.getName(), 0);
        }
        failIfUnsupportedMethod(command);
        failIfProductionNotConfirmed(command);

        AbstractMongoShellRepository mongoShellRepository = mongoRepositoryFactory.getShellRepository(
            executeMongoCommandDto.getConnectionUuid(), executeMongoCommandDto.getSessionKey()
        );
        long startNanos = System.nanoTime();
        try {
            String output = mongoShellResultFormatter.getText(command, mongoShellRepository.execute(command, databaseName));
            return getOkResult(output, databaseName, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
        }
        catch (MongoSocketException | MongoTimeoutException e) {
            throw MongoModuleException.serviceUnavailableCustom(e.getMessage());
        }
        catch (MongoException | JsonParseException e) {
            return getErrorResult(e.getMessage(), databaseName, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos));
        }
        catch (IllegalArgumentException e) {
            String error = __(MongoMessageEnum.WRONG_ARGUMENTS_X, command.getMethod().isEmpty() ? command.getType() : command.getMethod()) + " (" + e.getMessage() + ")";
            return getErrorResult(error, databaseName, 0);
        }
    }

    private ExecuteMongoCommandResultDto getOkResult(String output, String currentDatabase, long elapsedMs) {
        return ExecuteMongoCommandResultDto.fromPrimitives(Primitives.of(
            "output", output, "isError", false, "currentDatabase", currentDatabase, "elapsedMs", elapsedMs
        ));
    }

    /**
     * La salida de la consola con el prefijo "(error) ", como mongosh.
     */
    private ExecuteMongoCommandResultDto getErrorResult(String errorMessage, String currentDatabase, long elapsedMs) {
        return ExecuteMongoCommandResultDto.fromPrimitives(Primitives.of(
            "output", SharedConfigEnum.CONSOLE_ERROR_PREFIX + errorMessage, "isError", true, "currentDatabase", currentDatabase, "elapsedMs", elapsedMs
        ));
    }

    /**
     * Solo los metodos de coleccion de MongoShellMethodEnum.
     * @throws MongoModuleException 400
     */
    private void failIfUnsupportedMethod(MongoShellCommandEntity command) {
        if (!MongoShellCommandTypeEnum.COLLECTION_METHOD.equals(command.getType())) return;
        if (MongoShellMethodEnum.VALUES.contains(command.getMethod())) return;
        throw MongoModuleException.badRequestCustom(__(
            MongoMessageEnum.UNKNOWN_METHOD_X, command.getMethod(), String.join(", ", MongoShellMethodEnum.VALUES)
        ));
    }

    /**
     * @throws MongoModuleException
     */
    private void failIfProductionNotConfirmed(MongoShellCommandEntity command) {
        if (executeMongoCommandDto.isConfirmed()) return;
        if (!mongoDangerousCommandDetector.isDangerous(command)) return;
        ConnectionEntity connectionEntity = connectionsReaderSqliteRepository.getConnectionByUuid(executeMongoCommandDto.getConnectionUuid());
        if (connectionEntity == null || !connectionEntity.isProduction()) return;
        throw MongoModuleException.preconditionRequiredCustom(__(
            MongoMessageEnum.PRODUCTION_X_CONFIRM_X, connectionEntity.getConnectionName(), executeMongoCommandDto.getCommandLine()
        ));
    }

    /**
     * @throws MongoModuleException
     */
    private void failIfWrongInput() {
        if (executeMongoCommandDto.getConnectionUuid().isEmpty() || executeMongoCommandDto.getSessionKey().isEmpty()) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.FIELD_IS_REQUIRED_X, "connectionUuid, sessionKey"));
        }
        if (executeMongoCommandDto.getCommandLine().isEmpty()) {
            throw MongoModuleException.badRequestCustom(__(MongoMessageEnum.NOTHING_TO_EXECUTE));
        }
    }
}
