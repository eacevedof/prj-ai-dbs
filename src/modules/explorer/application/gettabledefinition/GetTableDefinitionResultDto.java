package modules.explorer.application.gettabledefinition;

import java.util.List;
import java.util.Map;

/**
 * La tabla tal como esta y lo que ofrecen los desplegables de Avanzado (motores y cotejamientos del servidor).
 */
public final class GetTableDefinitionResultDto {

    private final Map<String, Object> tableDefinition;
    private final List<String> engines;
    private final List<String> collations;

    @SuppressWarnings("unchecked")
    private GetTableDefinitionResultDto(Map<String, Object> primitives) {
        this.tableDefinition = primitives.get("tableDefinition") instanceof Map<?, ?> definition ? (Map<String, Object>) definition : Map.of();
        this.engines = primitives.get("engines") instanceof List<?> rawEngines ? (List<String>) rawEngines : List.of();
        this.collations = primitives.get("collations") instanceof List<?> rawCollations ? (List<String>) rawCollations : List.of();
    }

    public static GetTableDefinitionResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetTableDefinitionResultDto(primitives);
    }

    /**
     * La tabla como TableDefinitionEntity.toPrimitives().
     */
    public Map<String, Object> getTableDefinition() {
        return tableDefinition;
    }

    public List<String> getEngines() {
        return engines;
    }

    public List<String> getCollations() {
        return collations;
    }
}
