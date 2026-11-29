package modules.query.domain.entities;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.query.domain.enums.TableReadOnlyReasonEnum;

/**
 * Si una rejilla se edita contra su tabla (feature 6) y con que: el motivo si no (TableReadOnlyReasonEnum), las
 * columnas de la clave primaria en su orden, las autonumericas y las posiciones (en la rejilla) de las que son de solo
 * lectura (binarias, BIT, geometria, calculadas).
 */
public final class TableEditabilityEntity {

    private final String readOnlyReason;
    private final List<String> primaryKeyColumns;
    private final List<String> autoIncrementColumns;
    private final List<Integer> readOnlyColumnIndexes;

    private TableEditabilityEntity(Map<String, Object> primitives) {
        this.readOnlyReason = getTrimmedString(primitives.get("readOnlyReason"));
        this.primaryKeyColumns = getStrings(primitives.get("primaryKeyColumns"));
        this.autoIncrementColumns = getStrings(primitives.get("autoIncrementColumns"));
        List<Integer> indexes = new ArrayList<>();
        if (primitives.get("readOnlyColumnIndexes") instanceof List<?> list) {
            for (Object columnIndex : list) indexes.add(getInt(columnIndex));
        }
        this.readOnlyColumnIndexes = List.copyOf(indexes);
    }

    public static TableEditabilityEntity fromPrimitives(Map<String, Object> primitives) {
        return new TableEditabilityEntity(primitives);
    }

    public boolean isEditable() {
        return TableReadOnlyReasonEnum.NONE.equals(readOnlyReason);
    }

    /**
     * Una de TableReadOnlyReasonEnum (NONE si se edita).
     */
    public String getReadOnlyReason() {
        return readOnlyReason;
    }

    public List<String> getPrimaryKeyColumns() {
        return primaryKeyColumns;
    }

    public List<String> getAutoIncrementColumns() {
        return autoIncrementColumns;
    }

    public List<Integer> getReadOnlyColumnIndexes() {
        return readOnlyColumnIndexes;
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "readOnlyReason", readOnlyReason,
            "primaryKeyColumns", primaryKeyColumns,
            "autoIncrementColumns", autoIncrementColumns,
            "readOnlyColumnIndexes", readOnlyColumnIndexes
        );
    }

    private static List<String> getStrings(Object value) {
        List<String> strings = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) strings.add(getTrimmedString(item));
        }
        return List.copyOf(strings);
    }
}
