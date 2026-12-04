package modules.aichat.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;
import modules.connections.domain.enums.DbEngineEnum;
import modules.connections.application.createconnection.CreateConnectionDto;
import modules.connections.application.createconnection.CreateConnectionService;
import modules.connections.application.mothers.ConnectionPrimitivesMother;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsDto;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsResultDto;
import modules.aichat.application.getaiconnectiondefaults.GetAiConnectionDefaultsService;

/**
 * Como entra una conexion en la lista del chat: marcada salvo produccion, y "Escritura IA" solo en las locales.
 */
final class GetAiConnectionDefaultsServiceTest extends AbstractTestCase {

    private static final String TEST_NAME = "GetAiConnectionDefaultsServiceTest";

    @BeforeEach
    void bootDatabase() {
        bootFreshDatabase(TEST_NAME);
    }

    @Test
    void testALocalConnectionIsSelectedAndAllowsAiWrite() throws IOException {
        GetAiConnectionDefaultsResultDto getAiConnectionDefaultsResultDto = getDefaults(createSqliteConnection("loc-aichat", false));

        assertEquals("loc-aichat", getAiConnectionDefaultsResultDto.getConnectionName());
        assertEquals(DbEngineEnum.SQLITE, getAiConnectionDefaultsResultDto.getDbEngine());
        assertFalse(getAiConnectionDefaultsResultDto.isProduction());
        assertTrue(getAiConnectionDefaultsResultDto.isSelected());
        assertTrue(getAiConnectionDefaultsResultDto.isAiWrite());
    }

    @Test
    void testAProductionConnectionIsNotSelectedByDefault() throws IOException {
        GetAiConnectionDefaultsResultDto getAiConnectionDefaultsResultDto = getDefaults(createSqliteConnection("prod-aichat", true));

        assertTrue(getAiConnectionDefaultsResultDto.isProduction());
        assertFalse(getAiConnectionDefaultsResultDto.isSelected());
    }

    private GetAiConnectionDefaultsResultDto getDefaults(String connectionUuid) {
        return GetAiConnectionDefaultsService.getInstance().invoke(GetAiConnectionDefaultsDto.fromPrimitives(Primitives.of(
            AiChatKeyEnum.CONNECTION_UUID, connectionUuid
        )));
    }

    private String createSqliteConnection(String connectionName, boolean isProduction) throws IOException {
        Path folder = Files.createDirectories(Path.of("target", "test-home", TEST_NAME, "sqlite-folder").toAbsolutePath());
        Files.deleteIfExists(folder.resolve(connectionName + ".sqlite"));
        Map<String, Object> primitives = Primitives.merge(ConnectionPrimitivesMother.getValidLocal(connectionName), Primitives.of(
            "dbEngine", DbEngineEnum.SQLITE, "host", "", "port", "", "userName", "", "databaseName", folder.toString(), "isProduction", isProduction
        ));
        Map<String, Object> connection = CreateConnectionService.getInstance().invoke(CreateConnectionDto.fromPrimitives(primitives)).getConnection();
        return String.valueOf(connection.get(ConnectionsKeyEnum.CONNECTION_UUID));
    }
}
