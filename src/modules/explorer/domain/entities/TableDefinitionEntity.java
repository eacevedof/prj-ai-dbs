package modules.explorer.domain.entities;

import java.util.List;
import java.util.Map;

import modules.shared.domain.Primitives;
import static modules.shared.domain.Primitives.getUntrimmedString;

/**
 * Una tabla tal como la edita el "Alter Table": nombre, columnas en orden, clave primaria, indices, claves foraneas y
 * las opciones de la pestaña Avanzado. autoIncrement vacio = no se toca.
 */
public record TableDefinitionEntity(
    String tableName,
    List<TableColumnEntity> columns,
    List<String> primaryKeyColumns,
    List<TableIndexEntity> indexes,
    List<TableForeignKeyEntity> foreignKeys,
    String engine,
    String collation,
    String comment,
    String autoIncrement,
    String rowFormat
) {

    /**
     * Lo de toPrimitives(): asi viaja la tabla en los DTO (columnas, indices y claves foraneas como listas de mapas).
     */
    public static TableDefinitionEntity fromPrimitives(Map<String, Object> primitives) {
        return new TableDefinitionEntity(
            getUntrimmedString(primitives.get("tableName")),
            getMaps(primitives.get("columns")).stream().map(TableColumnEntity::fromPrimitives).toList(),
            getStrings(primitives.get("primaryKeyColumns")),
            getMaps(primitives.get("indexes")).stream().map(TableIndexEntity::fromPrimitives).toList(),
            getMaps(primitives.get("foreignKeys")).stream().map(TableForeignKeyEntity::fromPrimitives).toList(),
            getUntrimmedString(primitives.get("engine")),
            getUntrimmedString(primitives.get("collation")),
            getUntrimmedString(primitives.get("comment")),
            getUntrimmedString(primitives.get("autoIncrement")),
            getUntrimmedString(primitives.get("rowFormat"))
        );
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> getMaps(Object value) {
        return value instanceof List<?> list ? (List<Map<String, Object>>) list : List.of();
    }

    @SuppressWarnings("unchecked")
    private static List<String> getStrings(Object value) {
        return value instanceof List<?> list ? (List<String>) list : List.of();
    }

    public Map<String, Object> toPrimitives() {
        return Primitives.of(
            "tableName", tableName,
            "columns", columns.stream().map(TableColumnEntity::toPrimitives).toList(),
            "primaryKeyColumns", primaryKeyColumns,
            "indexes", indexes.stream().map(TableIndexEntity::toPrimitives).toList(),
            "foreignKeys", foreignKeys.stream().map(TableForeignKeyEntity::toPrimitives).toList(),
            "engine", engine,
            "collation", collation,
            "comment", comment,
            "autoIncrement", autoIncrement,
            "rowFormat", rowFormat
        );
    }
}
