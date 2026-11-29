package modules.query.domain;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import modules.shared.domain.Primitives;

import testcase.AbstractTestCase;

import modules.explorer.domain.enums.ExplorerKeyEnum;

import modules.query.domain.enums.TableReadOnlyReasonEnum;
import modules.query.domain.entities.TableEditabilityEntity;
import modules.query.domain.services.TableEditabilityChecker;

/**
 * Si una rejilla se edita contra su tabla (repaso DDD 34: antes lo decidia TableGridEditController).
 */
final class TableEditabilityCheckerTest extends AbstractTestCase {

    private static final List<Map<String, Object>> TABLE_COLUMNS = List.of(
        getColumn("id", "int", "PRI", "auto_increment"),
        getColumn("name", "varchar", "", ""),
        getColumn("photo", "blob", "", ""),
        getColumn("total", "int", "", "virtual generated")
    );

    @Test
    void testEditableWithTheWholeKeyAndReadOnlyColumns() {
        TableEditabilityEntity tableEditabilityEntity = TableEditabilityChecker.getInstance().getTableEditability(
            List.of("name", "photo", "id", "total"), TABLE_COLUMNS
        );

        assertTrue(tableEditabilityEntity.isEditable());
        assertEquals(List.of("id"), tableEditabilityEntity.getPrimaryKeyColumns());
        assertEquals(List.of("id"), tableEditabilityEntity.getAutoIncrementColumns());
        assertEquals(List.of(1, 3), tableEditabilityEntity.getReadOnlyColumnIndexes());
    }

    @Test
    void testReadOnlyReasons() {
        TableEditabilityChecker tableEditabilityChecker = TableEditabilityChecker.getInstance();

        assertEquals(TableReadOnlyReasonEnum.TABLE_NOT_FOUND, tableEditabilityChecker.getTableEditability(List.of("id"), List.of()).getReadOnlyReason());
        assertEquals(TableReadOnlyReasonEnum.NO_PRIMARY_KEY, tableEditabilityChecker.getTableEditability(
            List.of("name"), List.of(getColumn("name", "varchar", "", ""))
        ).getReadOnlyReason());
        assertEquals(TableReadOnlyReasonEnum.REPEATED_COLUMNS, tableEditabilityChecker.getTableEditability(List.of("id", "id"), TABLE_COLUMNS).getReadOnlyReason());
        assertEquals(TableReadOnlyReasonEnum.NOT_TABLE_COLUMNS, tableEditabilityChecker.getTableEditability(List.of("id", "x"), TABLE_COLUMNS).getReadOnlyReason());
        assertEquals(TableReadOnlyReasonEnum.PRIMARY_KEY_MISSING, tableEditabilityChecker.getTableEditability(List.of("name"), TABLE_COLUMNS).getReadOnlyReason());
        assertEquals(TableReadOnlyReasonEnum.BINARY_PRIMARY_KEY, tableEditabilityChecker.getTableEditability(
            List.of("hash"), List.of(getColumn("hash", "varbinary", "PRI", ""))
        ).getReadOnlyReason());
    }

    @Test
    void testSurvivesPrimitivesRoundTrip() {
        TableEditabilityEntity tableEditabilityEntity = TableEditabilityChecker.getInstance().getTableEditability(List.of("id", "photo"), TABLE_COLUMNS);

        TableEditabilityEntity copy = TableEditabilityEntity.fromPrimitives(tableEditabilityEntity.toPrimitives());

        assertEquals(tableEditabilityEntity.toPrimitives(), copy.toPrimitives());
    }

    private static Map<String, Object> getColumn(String columnName, String dataType, String columnKey, String extra) {
        return Primitives.of(
            ExplorerKeyEnum.COLUMN_NAME, columnName,
            ExplorerKeyEnum.DATA_TYPE, dataType,
            ExplorerKeyEnum.COLUMN_KEY, columnKey,
            ExplorerKeyEnum.EXTRA, extra
        );
    }
}
