package modules.aichat.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.bson.Document;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import modules.shared.domain.enums.SessionKeyEnum;
import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.application.mothers.ConnectionPrimitivesMother;
import modules.connections.infrastructure.factories.TargetSessionFactory;

import modules.query.domain.enums.QueryKeyEnum;
import modules.query.application.executequery.ExecuteQueryDto;
import modules.query.application.executequery.ExecuteQueryService;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.application.saveaiconfig.SaveAiConfigDto;
import modules.aichat.application.saveaidataconsent.SaveAiDataConsentDto;
import modules.aichat.application.sendchatmessage.SendChatMessageDto;
import modules.aichat.application.sendchatmessage.SendChatMessageResultDto;
import modules.aichat.application.saveaiconfig.SaveAiConfigService;
import modules.aichat.application.saveaidataconsent.SaveAiDataConsentService;
import modules.aichat.application.sendchatmessage.SendChatMessageService;
import modules.aichat.infrastructure.components.AiChatProgressListener;
import modules.aichat.infrastructure.components.AiChatProgressTracker;
import modules.aichat.infrastructure.FakeOpenAiServer;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * El bucle del chat con IA (feature 54, fase 2) contra una API falsa y una conexion SQLite de prueba. La API key es falsa
 * (sk-test-123). Cada caso del paso 90 tiene su metodo.
 */
final class SendChatMessageServiceTest extends AbstractTestCase {

    private static final String TEST_KEY = "sk-test-123";
    private static final String CHAT_ID = "aichat-test";
    private static final String SEED_SESSION = "test-seed";
    private static final String ALLOWED_NAME = "loc-aichat";
    private static final String OTHER_NAME = "loc-other";
    private static final String SELECT_COUNT = "SELECT COUNT(*) FROM orders";
    private static final String USER_TEXT = "How many orders?";
    private static final String DELETE_ONE = "DELETE FROM orders WHERE id = 1";

    private FakeOpenAiServer fakeOpenAiServer;
    private String allowedUuid;
    private String otherUuid;

    @BeforeEach
    void setUp() throws IOException {
        bootFreshDatabase("SendChatMessageServiceTest");
        fakeOpenAiServer = new FakeOpenAiServer();
        allowedUuid = createSqliteConnection(ALLOWED_NAME);
        otherUuid = createSqliteConnection(OTHER_NAME);
        seedOrders();
        saveConfig(fakeOpenAiServer.getBaseUrl());
    }

    @AfterEach
    void tearDown() {
        AiChatProgressTracker.getInstance().unregister(CHAT_ID);
        AiChatProgressTracker.getInstance().clearWriteGrants(CHAT_ID);
        AiChatProgressTracker.getInstance().clearCancelled(CHAT_ID);
        TargetSessionFactory.getInstance().closeSessions(CHAT_ID);
        fakeOpenAiServer.close();
    }

    @Test
    void testAnswerWithoutToolsReturnsTheTextAndTheTwoNewMessages() throws Exception {
        fakeOpenAiServer.enqueue(200, getAnswerReply("Hello"));

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertEquals("Hello", sendChatMessageResultDto.getAnswer());
        assertEquals(2, sendChatMessageResultDto.getMessages().size());
        assertFalse(sendChatMessageResultDto.isCancelled());
    }

    @Test
    void testRunSqlResultGoesBackToTheModelAndTheTokensAreSummed() throws Exception {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, SELECT_COUNT)));
        fakeOpenAiServer.enqueue(200, getAnswerReply("There are 3 orders"));

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertEquals("There are 3 orders", sendChatMessageResultDto.getAnswer());
        assertTrue(getToolMessageContent(fakeOpenAiServer.getRequests().get(1).body()).contains("3"));
        assertEquals(1, sendChatMessageResultDto.getToolSteps().size());
        assertEquals(AiToolEnum.RUN_SQL, sendChatMessageResultDto.getToolSteps().getFirst().get(AiChatKeyEnum.TOOL_NAME));
        assertEquals(SELECT_COUNT, sendChatMessageResultDto.getToolSteps().getFirst().get(AiChatKeyEnum.SUMMARY));
        assertFalse((Boolean) sendChatMessageResultDto.getToolSteps().getFirst().get(AiChatKeyEnum.IS_ERROR));
        assertEquals(20, sendChatMessageResultDto.getPromptTokens());
        assertEquals(10, sendChatMessageResultDto.getCompletionTokens());
    }

    @Test
    void testADeleteWithoutTheCheckAndWithoutAWindowIsRefusedAndTheTableKeepsItsRows() throws Exception {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getAnswerReply("I cannot delete anything"));

        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertTrue(getToolMessageContent(fakeOpenAiServer.getRequests().get(1).body()).startsWith(AiChatConfigEnum.TOOL_ERROR_PREFIX));
        assertEquals("3", getOrdersCount());
    }

    @Test
    void testWithTheWriteCheckTheDeleteRunsWithoutAskingAndReturnsTheAffectedRows() throws Exception {
        List<Map<String, Object>> writeRequests = registerWriteAnswers(AiChatConfigEnum.WRITE_DENIED);
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getAnswerReply("Deleted"));

        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid), List.of(allowedUuid));

        assertEquals(0, writeRequests.size());
        assertTrue(getToolMessageContent(fakeOpenAiServer.getRequests().get(1).body()).startsWith("OK: 1"));
        assertEquals("2", getOrdersCount());
    }

    @Test
    void testOnceAsksAgainOnTheNextWrite() throws Exception {
        List<Map<String, Object>> writeRequests = registerWriteAnswers(AiChatConfigEnum.WRITE_ONCE, AiChatConfigEnum.WRITE_ONCE);
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_2", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, "DELETE FROM orders WHERE id = 2")));
        fakeOpenAiServer.enqueue(200, getAnswerReply("Deleted two"));

        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertEquals(2, writeRequests.size());
        assertEquals(DELETE_ONE, writeRequests.getFirst().get(AiChatKeyEnum.SQL_QUERY));
        assertEquals(ALLOWED_NAME, writeRequests.getFirst().get(AiChatKeyEnum.CONNECTION_NAME));
        assertEquals("1", getOrdersCount());
    }

    @Test
    void testConversationAllowsTheNextWritesOnThatDatabaseWithoutAsking() throws Exception {
        List<Map<String, Object>> writeRequests = registerWriteAnswers(AiChatConfigEnum.WRITE_CONVERSATION);
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_2", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, "DELETE FROM orders WHERE id = 2")));
        fakeOpenAiServer.enqueue(200, getAnswerReply("Deleted two"));

        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertEquals(1, writeRequests.size());
        assertEquals("1", getOrdersCount());
    }

    @Test
    void testOnProductionEveryWriteIsAskedEvenWithTheCheckAndConversationDoesNotStick() throws Exception {
        String productionUuid = createSqliteConnection("prod-aichat", true);
        seedOrders(productionUuid);
        List<Map<String, Object>> writeRequests = registerWriteAnswers(AiChatConfigEnum.WRITE_CONVERSATION, AiChatConfigEnum.WRITE_DENIED);
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(productionUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_2", AiToolEnum.RUN_SQL, getSqlArguments(productionUuid, "DELETE FROM orders WHERE id = 2")));
        fakeOpenAiServer.enqueue(200, getAnswerReply("Deleted one"));

        getSendChatMessageResultDto(USER_TEXT, List.of(productionUuid), List.of(productionUuid));

        assertEquals(2, writeRequests.size());
        assertEquals(true, writeRequests.getFirst().get(AiChatKeyEnum.IS_PRODUCTION));
        assertTrue(getToolMessageContent(fakeOpenAiServer.getRequests().get(2).body(), 1).startsWith(AiChatConfigEnum.TOOL_ERROR_PREFIX));
        assertEquals("2", getOrdersCount(productionUuid));
    }

    @Test
    void testAfterAnAllowedWriteTheSessionIsReadOnlyAgain() throws Exception {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));
        fakeOpenAiServer.enqueue(200, getAnswerReply("Deleted"));
        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid), List.of(allowedUuid));

        Map<String, Object> queryResult = getRunSqlResult(CHAT_ID + SessionKeyEnum.SEPARATOR + allowedUuid, "INSERT INTO orders (total) VALUES (9)", allowedUuid);

        assertTrue(queryResult.get(QueryKeyEnum.ERROR_MESSAGE) != null);
        assertEquals("2", getOrdersCount());
    }

    @Test
    void testStopWhileTheDialogIsOpenCountsAsNo() throws Exception {
        AiChatProgressTracker.getInstance().register(CHAT_ID, new AiChatProgressListener() {
            @Override
            public CompletableFuture<String> onWriteRequested(Map<String, Object> writeRequest) {
                AiChatProgressTracker.getInstance().cancel(CHAT_ID);
                return new CompletableFuture<>();
            }
        });
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, DELETE_ONE)));

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertTrue(sendChatMessageResultDto.isCancelled());
        assertEquals("3", getOrdersCount());
    }

    @Test
    void testAConnectionOutsideTheAllowedListStopsTheQuestionWithABusinessError() {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(otherUuid, SELECT_COUNT)));

        AiChatException aiChatException = assertThrows(AiChatException.class, () -> getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid)));

        assertTrue(aiChatException.getMessage().contains(otherUuid));
        assertEquals(1, fakeOpenAiServer.getRequests().size());
    }

    @Test
    void testTenRoundsOfToolsEndWithTheLimitMessage() throws Exception {
        for (int round = 1; round <= AiChatConfigEnum.MAX_TOOL_ROUNDS; round++) {
            fakeOpenAiServer.enqueue(200, getToolCallReply("call_" + round, AiToolEnum.LIST_CONNECTIONS, "{}"));
        }

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertTrue(sendChatMessageResultDto.getAnswer().contains(String.valueOf(AiChatConfigEnum.MAX_TOOL_ROUNDS)));
        assertEquals(AiChatConfigEnum.MAX_TOOL_ROUNDS, fakeOpenAiServer.getRequests().size());
        assertFalse(sendChatMessageResultDto.isCancelled());
    }

    @Test
    void testAToolCallWithoutFunctionIsABadResponseNotAnUnexpectedError() throws Exception {
        Document callWithoutFunction = new Document(AiChatKeyEnum.ID, "call_1").append(AiChatKeyEnum.TYPE, AiChatConfigEnum.TYPE_FUNCTION);
        fakeOpenAiServer.enqueue(200, getReply(new Document(AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_ASSISTANT)
            .append(AiChatKeyEnum.CONTENT, null)
            .append(AiChatKeyEnum.TOOL_CALLS, List.of(callWithoutFunction))));

        AiChatException exception = assertThrows(AiChatException.class, () -> getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid)));

        assertEquals(AiChatConfigEnum.CODE_BAD_RESPONSE, exception.getCode());
        assertEquals(1, fakeOpenAiServer.getRequests().size());
    }

    @Test
    void testWithoutTheDataConsentNothingIsSentToTheProvider() {
        saveDataConsent(false);

        AiChatException aiChatException = assertThrows(AiChatException.class, () -> getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid)));

        assertEquals(AiChatMessageEnum.DATA_CONSENT_REQUIRED, aiChatException.getMessage());
        assertEquals(0, fakeOpenAiServer.getRequests().size());
    }

    @Test
    void testCancelledBeforeStartingMakesNoRequest() throws Exception {
        AiChatProgressTracker.getInstance().cancel(CHAT_ID);

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertTrue(sendChatMessageResultDto.isCancelled());
        assertEquals(0, fakeOpenAiServer.getRequests().size());
    }

    @Test
    void testSystemPromptListsTheAllowedConnectionAndNoOther() throws Exception {
        fakeOpenAiServer.enqueue(200, getAnswerReply("Hello"));

        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        String systemPrompt = getSystemMessageContent(fakeOpenAiServer.getRequests().getFirst().body());
        assertTrue(systemPrompt.contains(allowedUuid));
        assertTrue(systemPrompt.contains(ALLOWED_NAME));
        assertFalse(systemPrompt.contains(otherUuid));
    }

    @Test
    void testARunSqlOnAMissingTableComesBackAsErrorAndTheLoopContinues() throws Exception {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, "SELECT * FROM no_such_table")));
        fakeOpenAiServer.enqueue(200, getAnswerReply("That table does not exist"));

        SendChatMessageResultDto sendChatMessageResultDto = getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        assertEquals("That table does not exist", sendChatMessageResultDto.getAnswer());
        assertTrue(getToolMessageContent(fakeOpenAiServer.getRequests().get(1).body()).startsWith(AiChatConfigEnum.TOOL_ERROR_PREFIX));
        assertTrue((Boolean) sendChatMessageResultDto.getToolSteps().getFirst().get(AiChatKeyEnum.IS_ERROR));
    }

    @Test
    void testTheChatSessionIsReadOnlyEvenWhenSomeoneRunsAWriteByHandInIt() throws Exception {
        fakeOpenAiServer.enqueue(200, getToolCallReply("call_1", AiToolEnum.RUN_SQL, getSqlArguments(allowedUuid, SELECT_COUNT)));
        fakeOpenAiServer.enqueue(200, getAnswerReply("3"));
        getSendChatMessageResultDto(USER_TEXT, List.of(allowedUuid));

        Map<String, Object> queryResult = getRunSqlResult(CHAT_ID + SessionKeyEnum.SEPARATOR + allowedUuid, "INSERT INTO orders (total) VALUES (9)", allowedUuid);

        assertTrue(queryResult.get(QueryKeyEnum.ERROR_MESSAGE) != null);
        assertEquals("3", getOrdersCount());
    }

    private SendChatMessageResultDto getSendChatMessageResultDto(String userText, List<String> allowedConnectionUuids) throws Exception {
        return getSendChatMessageResultDto(userText, allowedConnectionUuids, List.of());
    }

    private SendChatMessageResultDto getSendChatMessageResultDto(String userText, List<String> allowedConnectionUuids, List<String> writeConnectionUuids) throws Exception {
        return SendChatMessageService.getInstance().invoke(SendChatMessageDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CHAT_ID, CHAT_ID,
            AiChatKeyEnum.MESSAGES, new ArrayList<Map<String, Object>>(),
            AiChatKeyEnum.USER_TEXT, userText,
            AiChatKeyEnum.ALLOWED_CONNECTION_UUIDS, allowedConnectionUuids,
            AiChatKeyEnum.WRITE_CONNECTION_UUIDS, writeConnectionUuids
        )));
    }

    /**
     * La ventana falsa: contesta al permiso de escritura con las respuestas dadas, en orden, y guarda cada peticion.
     */
    private List<Map<String, Object>> registerWriteAnswers(String... answers) {
        List<Map<String, Object>> writeRequests = new ArrayList<>();
        AiChatProgressTracker.getInstance().register(CHAT_ID, new AiChatProgressListener() {
            @Override
            public CompletableFuture<String> onWriteRequested(Map<String, Object> writeRequest) {
                writeRequests.add(writeRequest);
                return CompletableFuture.completedFuture(answers[writeRequests.size() - 1]);
            }
        });
        return writeRequests;
    }

    private String createSqliteConnection(String connectionName) throws IOException {
        return createSqliteConnection(connectionName, false);
    }

    private String createSqliteConnection(String connectionName, boolean isProduction) throws IOException {
        Path folder = Files.createDirectories(Path.of("target", "test-home", "SendChatMessageServiceTest", "sqlite-folder").toAbsolutePath());
        Files.deleteIfExists(folder.resolve(connectionName + ".sqlite"));
        Map<String, Object> primitives = Primitives.merge(ConnectionPrimitivesMother.getValidLocal(connectionName), Primitives.of(
            "dbEngine", DbEngineEnum.SQLITE, "host", "", "port", "", "userName", "", "databaseName", folder.toString(), "isProduction", isProduction
        ));
        Map<String, Object> connection = CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(primitives)).getConnection();
        return String.valueOf(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
    }

    private void seedOrders() {
        seedOrders(allowedUuid);
    }

    private void seedOrders(String connectionUuid) {
        for (String sql : List.of("DROP TABLE IF EXISTS orders", "CREATE TABLE orders (id INTEGER PRIMARY KEY, total REAL)",
            "INSERT INTO orders (total) VALUES (1), (2), (3)")) {
            assertEquals(null, getRunSqlResult(SEED_SESSION, sql, connectionUuid).get(QueryKeyEnum.ERROR_MESSAGE));
        }
        TargetSessionFactory.getInstance().closeSessions(SEED_SESSION);
    }

    private String getOrdersCount() {
        return getOrdersCount(allowedUuid);
    }

    private String getOrdersCount(String connectionUuid) {
        List<List<String>> rows = getRows(getRunSqlResult(SEED_SESSION, SELECT_COUNT, connectionUuid));
        TargetSessionFactory.getInstance().closeSessions(SEED_SESSION);
        return rows.getFirst().getFirst();
    }

    private Map<String, Object> getRunSqlResult(String sessionKey, String sql, String connectionUuid) {
        Map<String, Object> queryResult = ExecuteQueryService.getInstance().invoke(ExecuteQueryDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid,
            AiChatKeyEnum.SESSION_KEY, sessionKey,
            AiChatKeyEnum.DATABASE_NAME, "",
            AiChatKeyEnum.SQL_QUERY, sql,
            AiChatKeyEnum.MAX_ROWS, 100,
            AiChatKeyEnum.IS_CONFIRMED, true
        ))).getResults().getFirst();
        return queryResult;
    }

    @SuppressWarnings("unchecked")
    private List<List<String>> getRows(Map<String, Object> queryResult) {
        return (List<List<String>>) queryResult.get(QueryKeyEnum.ROWS);
    }

    private void saveConfig(String baseUrl) {
        SaveAiConfigService.getInstance().invoke(SaveAiConfigDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, baseUrl,
            AiChatKeyEnum.API_KEY, TEST_KEY,
            AiChatKeyEnum.MODEL, "gpt-test",
            AiChatKeyEnum.MAX_ROWS, AiChatConfigEnum.MAX_ROWS_DEFAULT
        )));
        saveDataConsent(true);
    }

    private void saveDataConsent(boolean isDataConsent) {
        SaveAiDataConsentService.getInstance().invoke(SaveAiDataConsentDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.IS_DATA_CONSENT, isDataConsent
        )));
    }

    private String getAnswerReply(String text) {
        return getReply(new Document(AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_ASSISTANT).append(AiChatKeyEnum.CONTENT, text));
    }

    private String getToolCallReply(String callId, String toolName, String argumentsJson) {
        Document call = new Document(AiChatKeyEnum.ID, callId)
            .append(AiChatKeyEnum.TYPE, AiChatConfigEnum.TYPE_FUNCTION)
            .append(AiChatKeyEnum.FUNCTION, new Document(AiChatKeyEnum.NAME, toolName).append(AiChatKeyEnum.ARGUMENTS, argumentsJson));
        return getReply(new Document(AiChatKeyEnum.ROLE, AiChatConfigEnum.ROLE_ASSISTANT)
            .append(AiChatKeyEnum.CONTENT, null)
            .append(AiChatKeyEnum.TOOL_CALLS, List.of(call)));
    }

    private String getSqlArguments(String connectionUuid, String sql) {
        return new Document(AiChatKeyEnum.CONNECTION_ID, connectionUuid)
            .append(AiChatKeyEnum.DATABASE, "")
            .append(AiChatKeyEnum.SQL, sql)
            .toJson();
    }

    private String getReply(Document message) {
        return new Document(AiChatKeyEnum.CHOICES, List.of(new Document(AiChatKeyEnum.MESSAGE, message)))
            .append(AiChatKeyEnum.USAGE, new Document(AiChatKeyEnum.USAGE_PROMPT_TOKENS, 10)
                .append(AiChatKeyEnum.USAGE_COMPLETION_TOKENS, 5))
            .toJson();
    }

    private String getSystemMessageContent(String requestBody) {
        return Document.parse(requestBody).getList(AiChatKeyEnum.MESSAGES, Document.class).getFirst().getString(AiChatKeyEnum.CONTENT);
    }

    private String getToolMessageContent(String requestBody) {
        return getToolMessageContent(requestBody, 0);
    }

    /**
     * @param index el n-esimo mensaje "tool" de la peticion (0 = el primero)
     */
    private String getToolMessageContent(String requestBody, int index) {
        int found = 0;
        for (Document message : Document.parse(requestBody).getList(AiChatKeyEnum.MESSAGES, Document.class)) {
            if (AiChatConfigEnum.ROLE_TOOL.equals(message.getString(AiChatKeyEnum.ROLE)) && found++ == index) {
                return message.getString(AiChatKeyEnum.CONTENT);
            }
        }
        throw new AssertionError("the request has no tool message " + index);
    }
}
