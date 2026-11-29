package modules.explorer.domain.entities;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Un indice que no es la clave primaria (la PK va en las columnas, como en SQLyog).
 *
 * originalName: el nombre en la BD; vacio en uno nuevo
 * indexType:    TableIndexTypeEnum: INDEX, UNIQUE, FULLTEXT o SPATIAL
 * columns:      las columnas en orden; una puede llevar prefijo, "nombre(10)"
 */
public final class TableIndexEntity {

    private final String originalName;
    private final String name;
    private final String indexType;
    private final List<String> columns;

    private TableIndexEntity(Map<String, Object> primitives) {
        this.originalName = getUntrimmedString(primitives.get("originalName"));
        this.name = getUntrimmedString(primitives.get("name"));
        this.indexType = getUntrimmedString(primitives.get("indexType"));
        this.columns = getList(primitives.get("columns"));
    }

    public static TableIndexEntity fromPrimitives(Map<String, Object> primitives) {
        return new TableIndexEntity(primitives);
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

    public String getIndexType() {
        return indexType;
    }

    public List<String> getColumns() {
        return columns;
    }

    public boolean isNew() {
        return originalName.isEmpty();
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "originalName", originalName,
            "name", name,
            "indexType", indexType,
            "columns", columns
        );
    }

    /**
     * Igualdad por valor (como el record que era): el editor de tablas compara lo original con lo editado.
     */
    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof TableIndexEntity that)) return false;
        return Objects.equals(originalName, that.originalName)
            && Objects.equals(name, that.name)
            && Objects.equals(indexType, that.indexType)
            && Objects.equals(columns, that.columns);
    }

    @Override
    public int hashCode() {
        return Objects.hash(originalName, name, indexType, columns);
    }
}
