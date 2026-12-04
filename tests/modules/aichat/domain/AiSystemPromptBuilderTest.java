package modules.aichat.domain;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.connections.domain.enums.ConnectionsKeyEnum;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.services.AiSystemPromptBuilder;

/**
 * El prompt de sistema (feature 54, fase 2): lista solo las conexiones que se le pasan y pone el tope de filas.
 */
final class AiSystemPromptBuilderTest extends AbstractTestCase {

    @Test
    void testEveryGivenConnectionIsListedWithItsFields() {
        String prompt = AiSystemPromptBuilder.getInstance().getPrompt(List.of(
            getConnection("conn-a", "prod-shop", "mysql", true, "shop"),
            getConnection("conn-b", "crm-local", "pgsql", false, "postgres")
        ), 200);

        assertTrue(prompt.contains("- conn-a | prod-shop | mysql | yes | shop | asks the user for each statement"));
        assertTrue(prompt.contains("- conn-b | crm-local | pgsql | no | postgres | asks the user"));
        assertEquals(2, getConnectionLinesCount(prompt));
    }

    @Test
    void testTheRowLimitAndTheRulesAreInThePrompt() {
        String prompt = AiSystemPromptBuilder.getInstance().getPrompt(List.of(
            getConnection("conn-a", "prod-shop", "mysql", false, "shop")
        ), 150);

        assertTrue(prompt.contains("results are capped at 150 rows"));
        assertFalse(prompt.contains("{maxRows}"));
        assertFalse(prompt.contains("{connections}"));
        assertTrue(prompt.contains("the app asks the user before running a write"));
    }

    @Test
    void testTheWriteColumnFollowsTheCheckButProductionAlwaysAsks() {
        Map<String, Object> localWithCheck = Primitives.merge(getConnection("conn-a", "local", "mysql", false, "shop"), Primitives.of(AiChatKeyEnum.IS_AI_WRITE, true));
        Map<String, Object> productionWithCheck = Primitives.merge(getConnection("conn-b", "prod", "mysql", true, "shop"), Primitives.of(AiChatKeyEnum.IS_AI_WRITE, true));

        String prompt = AiSystemPromptBuilder.getInstance().getPrompt(List.of(localWithCheck, productionWithCheck), 200);

        assertTrue(prompt.contains("- conn-a | local | mysql | no | shop | allowed"));
        assertTrue(prompt.contains("- conn-b | prod | mysql | yes | shop | asks the user for each statement"));
    }

    private int getConnectionLinesCount(String prompt) {
        return (int) prompt.lines().filter(line -> line.startsWith("- conn-")).count();
    }

    private Map<String, Object> getConnection(String uuid, String name, String engine, boolean isProduction, String database) {
        return Primitives.of(
            ConnectionsKeyEnum.CONNECTION_UUID, uuid,
            ConnectionsKeyEnum.CONNECTION_NAME, name,
            ConnectionsKeyEnum.DB_ENGINE, engine,
            ConnectionsKeyEnum.IS_PRODUCTION, isProduction,
            ConnectionsKeyEnum.DATABASE_NAME, database
        );
    }
}
