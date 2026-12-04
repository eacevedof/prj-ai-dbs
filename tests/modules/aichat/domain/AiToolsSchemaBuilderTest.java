package modules.aichat.domain;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.domain.services.AiToolsSchemaBuilder;

/**
 * Las herramientas que se le ofrecen al modelo (feature 54, fase 2): nombres y parametros obligatorios.
 */
final class AiToolsSchemaBuilderTest extends AbstractTestCase {

    @Test
    void testSqlEngineOffersTheFiveToolsWithTheirRequiredParameters() {
        List<Map<String, Object>> tools = AiToolsSchemaBuilder.getInstance().getTools(List.of("mysql"));

        assertEquals(5, tools.size());
        assertEquals(AiToolEnum.LIST_CONNECTIONS, getToolName(tools.get(0)));
        assertEquals(AiToolEnum.LIST_DATABASES, getToolName(tools.get(1)));
        assertEquals(AiToolEnum.LIST_TABLES, getToolName(tools.get(2)));
        assertEquals(AiToolEnum.DESCRIBE_TABLE, getToolName(tools.get(3)));
        assertEquals(AiToolEnum.RUN_SQL, getToolName(tools.get(4)));

        assertEquals(List.of(), getRequiredParams(tools.get(0)));
        assertEquals(List.of("connection_id"), getRequiredParams(tools.get(1)));
        assertEquals(List.of("connection_id", "database"), getRequiredParams(tools.get(2)));
        assertEquals(List.of("connection_id", "database", "table"), getRequiredParams(tools.get(3)));
        assertEquals(List.of("connection_id", "database", "sql"), getRequiredParams(tools.get(4)));
    }

    @Test
    void testEachToolIsAFunctionWithAnObjectSchema() {
        for (Map<String, Object> tool : AiToolsSchemaBuilder.getInstance().getTools(List.of("pgsql"))) {
            assertEquals("function", tool.get("type"));
            Map<String, Object> function = getMap(tool, "function");
            assertFalse(String.valueOf(function.get("description")).isBlank());
            assertEquals("object", getMap(function, "parameters").get("type"));
        }
    }

    @Test
    void testRedisAndMongoOfferListConnectionsAndRunCommandOnly() {
        for (String dbEngine : new String[]{"redis", "mongodb"}) {
            List<Map<String, Object>> tools = AiToolsSchemaBuilder.getInstance().getTools(List.of(dbEngine));

            assertEquals(2, tools.size());
            assertEquals(AiToolEnum.LIST_CONNECTIONS, getToolName(tools.get(0)));
            assertEquals(AiToolEnum.RUN_COMMAND, getToolName(tools.get(1)));
            assertEquals(List.of("connection_id", "database", "command"), getRequiredParams(tools.get(1)));
        }
    }

    @Test
    void testSqlAndRedisTogetherOfferEveryTool() {
        assertEquals(6, AiToolsSchemaBuilder.getInstance().getTools(List.of("mysql", "redis")).size());
    }

    @Test
    void testFilesOnlyOffersTheSqlTools() {
        List<Map<String, Object>> tools = AiToolsSchemaBuilder.getInstance().getTools(List.of("sqlite"));

        assertEquals(5, tools.size());
        assertTrue(tools.stream().noneMatch(tool -> AiToolEnum.RUN_COMMAND.equals(getToolName(tool))));
    }

    private String getToolName(Map<String, Object> tool) {
        return String.valueOf(getMap(tool, "function").get("name"));
    }

    @SuppressWarnings("unchecked")
    private List<String> getRequiredParams(Map<String, Object> tool) {
        return (List<String>) getMap(getMap(tool, "function"), "parameters").get("required");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> getMap(Map<String, Object> jsonObject, String key) {
        return (Map<String, Object>) jsonObject.get(key);
    }
}
