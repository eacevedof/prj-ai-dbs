package modules.aichat.domain;

import java.util.Map;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import static core.config.Global.__;

import testcase.AbstractTestCase;

import modules.aichat.domain.enums.AiChatKeyEnum;
import modules.aichat.domain.enums.AiChatMessageEnum;
import modules.aichat.domain.enums.AiToolEnum;
import modules.aichat.domain.services.AiToolSummaryBuilder;

/**
 * Lo que la ventana enseña antes de ejecutar una herramienta (feature 54, fase 2): la SQL, la BD, la tabla.
 */
final class AiToolSummaryBuilderTest extends AbstractTestCase {

    private final AiToolSummaryBuilder builder = AiToolSummaryBuilder.getInstance();

    @Test
    void testRunSqlShowsTheStatement() {
        assertEquals("SELECT COUNT(*) FROM orders", builder.getSummary(AiToolEnum.RUN_SQL, Primitives.of(
            AiChatKeyEnum.CONNECTION_ID, "conn-1",
            AiChatKeyEnum.DATABASE, "shop",
            AiChatKeyEnum.SQL, "SELECT COUNT(*) FROM orders"
        )));
    }

    @Test
    void testListToolsShowTheirScope() {
        assertEquals(__(AiChatMessageEnum.SUMMARY_DATABASES_OF_CONNECTION),
            builder.getSummary(AiToolEnum.LIST_DATABASES, Primitives.of(AiChatKeyEnum.CONNECTION_ID, "conn-1")));
        assertEquals(__(AiChatMessageEnum.SUMMARY_TABLES_OF_X, "shop"),
            builder.getSummary(AiToolEnum.LIST_TABLES, Primitives.of(AiChatKeyEnum.CONNECTION_ID, "conn-1", AiChatKeyEnum.DATABASE, "shop")));
        assertEquals(__(AiChatMessageEnum.SUMMARY_CONNECTIONS), builder.getSummary(AiToolEnum.LIST_CONNECTIONS, Map.of()));
    }

    @Test
    void testDescribeTableShowsDatabaseAndTable() {
        assertEquals(__(AiChatMessageEnum.SUMMARY_COLUMNS_OF_X, "shop.orders"), builder.getSummary(AiToolEnum.DESCRIBE_TABLE, Primitives.of(
            AiChatKeyEnum.CONNECTION_ID, "conn-1",
            AiChatKeyEnum.DATABASE, "shop",
            AiChatKeyEnum.TABLE, "orders"
        )));
    }

    @Test
    void testMissingArgumentsAndUnknownToolsDoNotFail() {
        assertEquals("", builder.getSummary(AiToolEnum.RUN_SQL, Map.of()));
        assertEquals("unknown_tool", builder.getSummary("unknown_tool", Map.of()));
    }
}
