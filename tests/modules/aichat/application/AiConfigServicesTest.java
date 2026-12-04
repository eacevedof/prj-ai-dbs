package modules.aichat.application;

import java.io.IOException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;
import modules.shared.infrastructure.factories.DbFactory;

import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiConfigColumnEnum;
import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.listaimodels.ListAiModelsDto;
import modules.aichat.application.listaimodels.ListAiModelsResultDto;
import modules.aichat.application.saveaiconfig.SaveAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.listaimodels.ListAiModelsService;
import modules.aichat.application.saveaiconfig.SaveAiConfigService;
import modules.aichat.infrastructure.FakeOpenAiServer;
import modules.aichat.domain.exceptions.AiChatException;

/**
 * La configuracion de la IA (feature 54, fase 1): guardar y leer, cifrado de la key y la lista de modelos contra una
 * API falsa.
 */
final class AiConfigServicesTest extends AbstractTestCase {

    private static final String TEST_KEY = "sk-test-123";

    @BeforeEach
    void bootDatabase() {
        bootFreshDatabase("AiConfigServicesTest");
    }

    @Test
    void testWithoutRowTheDefaultsApplyAndItIsNotConfigured() {
        GetAiConfigResultDto config = getConfig();

        assertEquals(AiChatConfigEnum.PROVIDER_OPENAI, config.getProvider());
        assertEquals(AiChatConfigEnum.DEFAULT_BASE_URL, config.getBaseUrl());
        assertEquals("", config.getApiKey());
        assertEquals("", config.getModel());
        assertEquals(AiChatConfigEnum.MAX_ROWS_DEFAULT, config.getMaxRows());
        assertFalse(config.isDataConsent());
        assertFalse(config.isConfigured());
    }

    @Test
    void testSavedConfigIsReadBackAndTheBaseUrlLosesItsTrailingSlash() {
        save("https://api.example.test/v1/", TEST_KEY, "gpt-test", 50);

        GetAiConfigResultDto config = getConfig();
        assertEquals("https://api.example.test/v1", config.getBaseUrl());
        assertEquals(TEST_KEY, config.getApiKey());
        assertEquals("gpt-test", config.getModel());
        assertEquals(50, config.getMaxRows());
        assertTrue(config.isConfigured());
    }

    @Test
    void testWritesWithoutSessionGuardAreOffByDefaultAndTheChoiceIsSaved() {
        assertFalse(getConfig().isWriteWithoutSessionGuard());
        save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", AiChatConfigEnum.MAX_ROWS_DEFAULT);
        assertFalse(getConfig().isWriteWithoutSessionGuard());

        SaveAiConfigService.getInstance().invoke(SaveAiConfigDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, AiChatConfigEnum.DEFAULT_BASE_URL,
            AiChatKeyEnum.API_KEY, TEST_KEY,
            AiChatKeyEnum.MODEL, "gpt-test",
            AiChatKeyEnum.MAX_ROWS, AiChatConfigEnum.MAX_ROWS_DEFAULT,
            AiChatKeyEnum.IS_WRITE_WITHOUT_SESSION_GUARD, true
        )));

        assertTrue(getConfig().isWriteWithoutSessionGuard());
    }

    @Test
    void testWithoutKeyTheConfigurationIsNotComplete() {
        save(AiChatConfigEnum.DEFAULT_BASE_URL, "", "gpt-test", AiChatConfigEnum.MAX_ROWS_DEFAULT);

        assertFalse(getConfig().isConfigured());
    }

    @Test
    void testTheKeyIsNotStoredInClearText() throws SQLException {
        save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", AiChatConfigEnum.MAX_ROWS_DEFAULT);

        String storedKey = readStoredApiKey();
        assertTrue(storedKey.startsWith("dpapi:") || storedKey.startsWith("aes:"));
        assertFalse(storedKey.contains(TEST_KEY));
    }

    @Test
    void testRejectsBadBaseUrlAndRowsOutOfRange() {
        assertThrows(AiChatException.class, () -> save("ftp://example.test", TEST_KEY, "gpt-test", 10));
        assertThrows(AiChatException.class, () -> save("http://a b", TEST_KEY, "gpt-test", 10));
        assertThrows(AiChatException.class, () -> save("https://", TEST_KEY, "gpt-test", 10));
        assertThrows(AiChatException.class, () -> listModels("http://a b", TEST_KEY));
        assertThrows(AiChatException.class, () -> save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", 0));
        assertThrows(AiChatException.class, () -> save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", 1001));
    }

    @Test
    void testAKeyWithControlCharactersIsRejectedWithoutEchoingIt() throws IOException {
        String keyWithLineBreak = "sk-secret-part1\nsk-secret-part2";
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            AiChatException saveException = assertThrows(AiChatException.class, () -> save(fakeOpenAiServer.getBaseUrl(), keyWithLineBreak, "gpt-test", 10));
            AiChatException listException = assertThrows(AiChatException.class, () -> listModels(fakeOpenAiServer.getBaseUrl(), keyWithLineBreak));
            AiChatException tabException = assertThrows(AiChatException.class, () -> listModels(fakeOpenAiServer.getBaseUrl(), "sk-a\u0007b"));

            assertEquals(__(AiChatMessageEnum.INVALID_API_KEY_CHARS), saveException.getMessage());
            assertEquals(__(AiChatMessageEnum.INVALID_API_KEY_CHARS), listException.getMessage());
            assertEquals(__(AiChatMessageEnum.INVALID_API_KEY_CHARS), tabException.getMessage());
            assertFalse(saveException.getMessage().contains("sk-secret"));
            assertFalse(listException.getMessage().contains("sk-secret"));
            assertTrue(fakeOpenAiServer.getRequests().isEmpty());
            assertFalse(getConfig().isConfigured());
        }
    }

    @Test
    void testABaseUrlWithSpacesOrControlCharactersIsRejectedWithoutTheKey() {
        for (String baseUrl : List.of("http://exa mple.test", "https://example.test/v 1", "http://example.test/\u0001v1", "http://[bad")) {
            AiChatException saveException = assertThrows(AiChatException.class, () -> save(baseUrl, TEST_KEY, "gpt-test", 10));
            AiChatException listException = assertThrows(AiChatException.class, () -> listModels(baseUrl, TEST_KEY));

            assertEquals(__(AiChatMessageEnum.INVALID_BASE_URL), saveException.getMessage());
            assertEquals(__(AiChatMessageEnum.INVALID_BASE_URL), listException.getMessage());
            assertFalse(saveException.getMessage().contains(TEST_KEY));
        }
    }

    @Test
    void testListsTheModelsSortedWithTheBearerKey() throws IOException, InterruptedException {
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            fakeOpenAiServer.enqueue(200, "{\"data\":[{\"id\":\"model-b\"},{\"id\":\"model-a\"}]}");

            List<String> modelIds = listModels(fakeOpenAiServer.getBaseUrl(), TEST_KEY).getModelIds();

            assertEquals(List.of("model-a", "model-b"), modelIds);
            FakeOpenAiServer.Request request = fakeOpenAiServer.getRequests().getFirst();
            assertEquals("GET", request.method());
            assertEquals("/v1/models", request.path());
            assertEquals("Bearer " + TEST_KEY, request.authorization());
        }
    }

    @Test
    void testA401SaysTheKeyIsNotValidAndNeverEchoesIt() throws IOException {
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            fakeOpenAiServer.enqueue(401, "{\"error\":{\"message\":\"Incorrect API key provided\"}}");

            AiChatException exception = assertThrows(AiChatException.class, () -> listModels(fakeOpenAiServer.getBaseUrl(), TEST_KEY));

            assertEquals(401, exception.getCode());
            assertFalse(exception.getMessage().contains(TEST_KEY));
        }
    }

    @Test
    void testAServerThatIsDownRaisesAnIoExceptionForTheController() throws IOException {
        String baseUrl;
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            baseUrl = fakeOpenAiServer.getBaseUrl();
        }

        IOException exception = assertThrows(IOException.class, () -> listModels(baseUrl, TEST_KEY));

        assertFalse(String.valueOf(exception.getMessage()).contains(TEST_KEY));
    }

    @Test
    void testMissingKeyIsRejectedBeforeAskingTheApi() throws IOException {
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            assertThrows(AiChatException.class, () -> listModels(fakeOpenAiServer.getBaseUrl(), ""));

            assertTrue(fakeOpenAiServer.getRequests().isEmpty());
        }
    }

    private void save(String baseUrl, String apiKey, String model, int maxRows) {
        SaveAiConfigService.getInstance().invoke(SaveAiConfigDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, baseUrl,
            AiChatKeyEnum.API_KEY, apiKey,
            AiChatKeyEnum.MODEL, model,
            AiChatKeyEnum.MAX_ROWS, maxRows
        )));
    }

    private GetAiConfigResultDto getConfig() {
        return GetAiConfigService.getInstance().invoke(GetAiConfigDto.fromPrimitives(Primitives.of()));
    }

    private ListAiModelsResultDto listModels(String baseUrl, String apiKey) throws IOException, InterruptedException {
        return ListAiModelsService.getInstance().invoke(ListAiModelsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, baseUrl,
            AiChatKeyEnum.API_KEY, apiKey
        )));
    }

    private String readStoredApiKey() throws SQLException {
        try (Statement statement = DbFactory.getInstance().getSqlitePdo().createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT api_key FROM app_ai_config WHERE id = 1")) {
            resultSet.next();
            return resultSet.getString(AiConfigColumnEnum.API_KEY);
        }
    }
}
