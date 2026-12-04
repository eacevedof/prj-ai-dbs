package modules.explorer.application.emptydatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getInt;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class EmptyDatabaseResultDto {

    private final int droppedTables;
    private final int droppedViews;
    private final String emptySql;

    private EmptyDatabaseResultDto(Map<String, Object> primitives) {
        this.droppedTables = getInt(primitives.get(ExplorerKeyEnum.DROPPED_TABLES));
        this.droppedViews = getInt(primitives.get(ExplorerKeyEnum.DROPPED_VIEWS));
        this.emptySql = getTrimmedString(primitives.get(ExplorerKeyEnum.EMPTY_SQL));
    }

    public static EmptyDatabaseResultDto fromPrimitives(Map<String, Object> primitives) {
        return new EmptyDatabaseResultDto(primitives);
    }

    public int getDroppedTables() {
        return droppedTables;
    }

    public int getDroppedViews() {
        return droppedViews;
    }

    /**
     * Las sentencias lanzadas, separadas por ";"; vacio si la BD ya no tenia tablas ni vistas.
     */
    public String getEmptySql() {
        return emptySql;
    }
}
