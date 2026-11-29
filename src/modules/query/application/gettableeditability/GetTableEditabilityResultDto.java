package modules.query.application.gettableeditability;

import java.util.Map;

public final class GetTableEditabilityResultDto {

    private final Map<String, Object> editability;

    @SuppressWarnings("unchecked")
    private GetTableEditabilityResultDto(Map<String, Object> primitives) {
        Object editabilityValue = primitives.get("editability");
        this.editability = editabilityValue instanceof Map<?, ?> map ? Map.copyOf((Map<String, Object>) map) : Map.of();
    }

    public static GetTableEditabilityResultDto fromPrimitives(Map<String, Object> primitives) {
        return new GetTableEditabilityResultDto(primitives);
    }

    /**
     * Las claves de TableEditabilityEntity.toPrimitives: el motivo si no se edita, la clave primaria, las autonumericas
     * y las columnas de solo lectura.
     */
    public Map<String, Object> getEditability() {
        return editability;
    }
}
