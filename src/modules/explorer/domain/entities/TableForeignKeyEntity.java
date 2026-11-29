package modules.explorer.domain.entities;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Una clave foranea.
 *
 * originalName:    el nombre de la restriccion en la BD; vacio en una nueva
 * referencedTable: la tabla padre, de la misma BD
 * onDelete:        y onUpdate: ForeignKeyActionEnum (RESTRICT, CASCADE, SET NULL, NO ACTION)
 */
public final class TableForeignKeyEntity {

    private final String originalName;
    private final String name;
    private final List<String> columns;
    private final String referencedTable;
    private final List<String> referencedColumns;
    private final String onDelete;
    private final String onUpdate;

    private TableForeignKeyEntity(Map<String, Object> primitives) {
        this.originalName = getUntrimmedString(primitives.get("originalName"));
        this.name = getUntrimmedString(primitives.get("name"));
        this.columns = getList(primitives.get("columns"));
        this.referencedTable = getUntrimmedString(primitives.get("referencedTable"));
        this.referencedColumns = getList(primitives.get("referencedColumns"));
        this.onDelete = getUntrimmedString(primitives.get("onDelete"));
        this.onUpdate = getUntrimmedString(primitives.get("onUpdate"));
    }

    public static TableForeignKeyEntity fromPrimitives(Map<String, Object> primitives) {
        return new TableForeignKeyEntity(primitives);
    }

    @SuppressWarnings("unchecked")
    private <T> List<T> getList(Object value) {
        return value instanceof List<?> list ? (List<T>) list : List.of();
    }

    public String getOriginalName() {
        return originalName;
    }

    public String getName() {
        return name;
    }

    public List<String> getColumns() {
        return columns;
    }

    public String getReferencedTable() {
        return referencedTable;
    }

    public List<String> getReferencedColumns() {
        return referencedColumns;
    }

    public String getOnDelete() {
        return onDelete;
    }

    public String getOnUpdate() {
        return onUpdate;
    }

    public boolean isNew() {
        return originalName.isEmpty();
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "originalName", originalName,
            "name", name,
            "columns", columns,
            "referencedTable", referencedTable,
            "referencedColumns", referencedColumns,
            "onDelete", onDelete,
            "onUpdate", onUpdate
        );
    }

    /**
     * Igualdad por valor (como el record que era): el editor de tablas compara lo original con lo editado.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TableForeignKeyEntity that)) return false;
        return Objects.equals(originalName, that.originalName)
            && Objects.equals(name, that.name)
            && Objects.equals(columns, that.columns)
            && Objects.equals(referencedTable, that.referencedTable)
            && Objects.equals(referencedColumns, that.referencedColumns)
            && Objects.equals(onDelete, that.onDelete)
            && Objects.equals(onUpdate, that.onUpdate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(originalName, name, columns, referencedTable, referencedColumns, onDelete, onUpdate);
    }
}
