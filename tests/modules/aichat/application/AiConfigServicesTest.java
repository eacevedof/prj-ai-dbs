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

import testcase.AbstractTestCase;

import modules.aichat.application.getaiconfig.GetAiConfigDto;
import modules.aichat.application.getaiconfig.GetAiConfigResultDto;
import modules.aichat.application.getaiconfig.GetAiConfigService;
import modules.aichat.application.listaimodels.ListAiModelsDto;
import modules.aichat.application.listaimodels.ListAiModelsResultDto;
import modules.aichat.application.listaimodels.ListAiModelsService;
import modules.aichat.application.saveaiconfig.SaveAiConfigDto;
import modules.aichat.application.saveaiconfig.SaveAiConfigService;
import modules.aichat.domain.enums.AiChatConfigEnum;
import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.exceptions.AiChatException;
import modules.aichat.infrastructure.FakeOpenAiServer;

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
        assertThrows(AiChatException.class, () -> save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", 0));
        assertThrows(AiChatException.class, () -> save(AiChatConfigEnum.DEFAULT_BASE_URL, TEST_KEY, "gpt-test", 1001));
    }

    @Test
    void testListsTheModelsSortedWithTheBearerKey() throws IOException {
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
    void testAServerThatIsDownSaysItCannotConnect() throws IOException {
        String baseUrl;
        try (FakeOpenAiServer fakeOpenAiServer = new FakeOpenAiServer()) {
            baseUrl = fakeOpenAiServer.getBaseUrl();
        }

        AiChatException exception = assertThrows(AiChatException.class, () -> listModels(baseUrl, TEST_KEY));

        assertEquals(503, exception.getCode());
        assertFalse(exception.getMessage().contains(TEST_KEY));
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

    private ListAiModelsResultDto listModels(String baseUrl, String apiKey) {
        return ListAiModelsService.getInstance().invoke(ListAiModelsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.BASE_URL, baseUrl,
            AiChatKeyEnum.API_KEY, apiKey
        )));
    }

    private String readStoredApiKey() throws SQLException {
        try (Statement statement = DbFactory.getInstance().getSqlitePdo().createStatement();
             ResultSet resultSet = statement.executeQuery("SELECT api_key FROM app_ai_config WHERE id = 1")) {
            resultSet.next();
            return resultSet.getString("api_key");
        }
    }
}
