package modules.shared.infrastructure;

import org.junit.jupiter.api.Test;

import testcase.AbstractTestCase;

import modules.shared.infrastructure.components.console.ConsoleHistoryComponent;

/**
 * El historial de las consolas de MongoDB y Redis: sin repetidos, la ultima al final y las flechas sin salirse.
 */
final class ConsoleHistoryComponentTest extends AbstractTestCase {

    @Test
    void testHistoryMovesWithoutRepeatsAndEndsInAnEmptyLine() {
        ConsoleHistoryComponent consoleHistoryComponent = ConsoleHistoryComponent.getInstance();
        assertTrue(consoleHistoryComponent.isEmpty());

        consoleHistoryComponent.add("a");
        consoleHistoryComponent.add("b");
        consoleHistoryComponent.add("a");
        assertEquals("", consoleHistoryComponent.getCurrentCommandLine());
        consoleHistoryComponent.move(-1);
        assertEquals("a", consoleHistoryComponent.getCurrentCommandLine());
        consoleHistoryComponent.move(-1);
        consoleHistoryComponent.move(-1);
        assertEquals("b", consoleHistoryComponent.getCurrentCommandLine());
        consoleHistoryComponent.move(1);
        consoleHistoryComponent.move(1);
        consoleHistoryComponent.move(1);
        assertEquals("", consoleHistoryComponent.getCurrentCommandLine());
    }
}
