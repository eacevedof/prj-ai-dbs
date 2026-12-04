package modules.explorer.application.droptables;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class DropTablesResultDto {

    private final int droppedTables;
    private final String dropSql;

    private DropTablesResultDto(Map<String, Object> primitives) {
        this.droppedTables = getInt(primitives.get(ExplorerKeyEnum.DROPPED_TABLES));
        this.dropSql = getTrimmedString(primitives.get(ExplorerKeyEnum.DROP_SQL));
    }

    public static DropTablesResultDto fromPrimitives(Map<String, Object> primitives) {
        return new DropTablesResultDto(primitives);
    }

    public int getDroppedTables() {
        return droppedTables;
    }

    public String getDropSql() {
        return dropSql;
    }
}
