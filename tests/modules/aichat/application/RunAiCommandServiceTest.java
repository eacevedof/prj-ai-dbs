package modules.aichat.application;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.infrastructure.factories.MongoSessionFactory;
import modules.connections.infrastructure.factories.RedisSessionFactory;

import modules.redis.application.executecommand.ExecuteRedisCommandDto;
import modules.redis.application.executecommand.ExecuteRedisCommandService;

import modules.mongo.application.executecommand.ExecuteMongoCommandDto;
import modules.mongo.application.executecommand.ExecuteMongoCommandService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.application.runaitool.RunAiToolDto;
import modules.aichat.application.runaitool.RunAiToolResultDto;
import modules.aichat.application.runaitool.RunAiToolService;

/**
 * run_command contra un Redis y un MongoDB reales: solo si existen AIDBS_TEST_REDIS=host:puerto:password y
 * AIDBS_TEST_MONGO=host:puerto:usuario:password (make test-mysql los levanta desechables). Usa las BD 3, 4 y 7 de
 * Redis y las BD aidbs_ai_it y aidbs_ai_it2 de MongoDB; las vacia al acabar.
 */
final class RunAiCommandServiceTest extends AbstractTestCase {

    private static final String CHAT_ID = "aichat-command-test";
    private static final String SEED_SESSION = "aichat-command-seed";
    private static final String DEFAULT_REDIS_DATABASE = "7";
    private static final String MONGO_DATABASE = "aidbs_ai_it";
    private static final String MONGO_OTHER_DATABASE = "aidbs_ai_it2";
    private static final String REDIS_KEY = "aichat:key";

    private static String[] redis;
    private static String[] mongo;
    private static String redisUuid;
    private static String mongoUuid;

    @BeforeAll
    static void seed() throws IOException {
        bootFreshDatabase("RunAiCommandServiceTest");
        String testRedis = System.getenv("AIDBS_TEST_REDIS");
        if (testRedis != null && !testRedis.isBlank()) {
            redis = testRedis.split(":", 3);
            redisUuid = createConnection(Primitives.of(
                "connectionName", "redis-ai", "dbEngine", DbEngineEnum.REDIS, "host", redis[0], "port", redis[1],
                "userPassword", redis[2], "databaseName", DEFAULT_REDIS_DATABASE
            ));
            for (String database : List.of("3", "4", DEFAULT_REDIS_DATABASE)) {
                executeRedis("SELECT " + database);
                executeRedis("SET " + REDIS_KEY + " value-" + database);
            }
        }
        String testMongo = System.getenv("AIDBS_TEST_MONGO");
        if (testMongo != null && !testMongo.isBlank()) {
            mongo = testMongo.split(":", 4);
            mongoUuid = createConnection(Primitives.of(
                "connectionName", "mongo-ai", "dbEngine", DbEngineEnum.MONGODB, "host", mongo[0], "port", mongo[1],
                "userName", mongo[2], "userPassword", mongo[3], "databaseName", MONGO_DATABASE
            ));
            executeMongo(MONGO_DATABASE, "db.items.insertOne({name: \"default-db\"})");
            executeMongo(MONGO_OTHER_DATABASE, "db.items.insertOne({name: \"other-db\"})");
        }
    }

    @AfterAll
    static void cleanUp() {
        if (redisUuid != null) {
            for (String database : List.of("3", "4", DEFAULT_REDIS_DATABASE)) {
                executeRedis("SELECT " + database);
                executeRedis("FLUSHDB");
            }
        }
        if (mongoUuid != null) {
            executeMongo(MONGO_DATABASE, "db.dropDatabase()");
            executeMongo(MONGO_OTHER_DATABASE, "db.dropDatabase()");
        }
        RedisSessionFactory.getInstance().closeAll();
        MongoSessionFactory.getInstance().closeAll();
    }

    @Test
    void testRedisSelectsTheChosenDatabaseBeforeTheCommand() throws Exception {
        Assumptions.assumeTrue(redisUuid != null, "AIDBS_TEST_REDIS not set: Redis tests skipped");

        RunAiToolResultDto threeResultDto = runCommand(redisUuid, "3", "GET " + REDIS_KEY);
        RunAiToolResultDto fourResultDto = runCommand(redisUuid, "4", "GET " + REDIS_KEY);

        assertFalse(threeResultDto.isError());
        assertTrue(threeResultDto.getContent().contains("value-3"));
        assertTrue(fourResultDto.getContent().contains("value-4"));
    }

    @Test
    void testRedisWithoutDatabaseGoesBackToTheDefaultOneOfTheConnection() throws Exception {
        Assumptions.assumeTrue(redisUuid != null, "AIDBS_TEST_REDIS not set: Redis tests skipped");
        runCommand(redisUuid, "3", "GET " + REDIS_KEY);

        RunAiToolResultDto defaultResultDto = runCommand(redisUuid, "", "GET " + REDIS_KEY);

        assertTrue(defaultResultDto.getContent().contains("value-" + DEFAULT_REDIS_DATABASE));
    }

    @Test
    void testRedisFailedSelectIsTheResultAndTheCommandDoesNotRun() throws Exception {
        Assumptions.assumeTrue(redisUuid != null, "AIDBS_TEST_REDIS not set: Redis tests skipped");

        RunAiToolResultDto runAiToolResultDto = runCommand(redisUuid, "999", "GET " + REDIS_KEY);

        assertTrue(runAiToolResultDto.isError());
        assertFalse(runAiToolResultDto.getContent().contains("value-"));
    }

    @Test
    void testRedisInvalidDatabaseIsRefusedBeforeAnything() throws Exception {
        Assumptions.assumeTrue(redisUuid != null, "AIDBS_TEST_REDIS not set: Redis tests skipped");

        RunAiToolResultDto runAiToolResultDto = runCommand(redisUuid, "abc", "GET " + REDIS_KEY);

        assertTrue(runAiToolResultDto.isError());
        assertTrue(runAiToolResultDto.getContent().contains(__(AiChatMessageEnum.INVALID_REDIS_DATABASE_X, "abc")));
    }

    @Test
    void testMongoReadsTheChosenDatabaseOrTheDefaultOneOfTheConnection() throws Exception {
        Assumptions.assumeTrue(mongoUuid != null, "AIDBS_TEST_MONGO not set: MongoDB tests skipped");

        RunAiToolResultDto defaultResultDto = runCommand(mongoUuid, "", "db.items.find({})");
        RunAiToolResultDto otherResultDto = runCommand(mongoUuid, MONGO_OTHER_DATABASE, "db.items.find({})");

        assertTrue(defaultResultDto.getContent().contains("default-db"));
        assertTrue(otherResultDto.getContent().contains("other-db"));
    }

    @Test
    void testMongoJsonEscapeCannotSmuggleAnOutStageThroughTheReadPath() throws Exception {
        Assumptions.assumeTrue(mongoUuid != null, "AIDBS_TEST_MONGO not set: MongoDB tests skipped");

        // el escape de barra y u dentro de la cadena: Document.parse lo decodificaria a $out
        RunAiToolResultDto runAiToolResultDto = runCommand(
            mongoUuid, "", "db.items.aggregate([{\"$\\u006fut\": \"smuggled\"}])"
        );
        RunAiToolResultDto collectionsResultDto = runCommand(mongoUuid, "", "show collections");

        assertTrue(runAiToolResultDto.isError());
        assertTrue(runAiToolResultDto.getContent().startsWith(AiChatConfigEnum.TOOL_ERROR_PREFIX));
        assertFalse(collectionsResultDto.getContent().contains("smuggled"));
    }

    private RunAiToolResultDto runCommand(String connectionUuid, String database, String command) throws Exception {
        String argumentsJson = new org.bson.Document(AiChatKeyEnum.CONNECTION_ID, connectionUuid)
            .append(AiChatKeyEnum.DATABASE, database)
            .append(AiChatKeyEnum.COMMAND, command)
            .toJson();
        return RunAiToolService.getInstance().invoke(RunAiToolDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CHAT_ID, CHAT_ID,
            AiChatKeyEnum.TOOL_NAME, AiToolEnum.RUN_COMMAND,
            AiChatKeyEnum.ARGUMENTS_JSON, argumentsJson,
            AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS, List.of(connectionUuid),
            AiChatKeyEnum.MAX_ROWS, AiChatConfigEnum.MAX_ROWS_DEFAULT
        )));
    }

    private static String createConnection(Map<String, Object> form) throws IOException {
        return String.valueOf(CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(form))
            .getConnection().get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    private static void executeRedis(String commandLine) {
        ExecuteRedisCommandService.getInstance().invoke(ExecuteRedisCommandDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, redisUuid,
            AiChatKeyEnum.SESSION_KEY, SEED_SESSION,
            AiChatKeyEnum.COMMAND_LINE, commandLine,
            AiChatKeyEnum.IS_CONFIRMED, true
        )));
    }

    private static void executeMongo(String database, String commandLine) {
        ExecuteMongoCommandService.getInstance().invoke(ExecuteMongoCommandDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, mongoUuid,
            AiChatKeyEnum.SESSION_KEY, SEED_SESSION,
            AiChatKeyEnum.DATABASE_NAME, database,
            AiChatKeyEnum.COMMAND_LINE, commandLine,
            AiChatKeyEnum.IS_CONFIRMED, true
        )));
    }
}
