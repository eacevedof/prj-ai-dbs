package modules.dbcopy.application.listcopytargets;

import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class ListCopyTargetsResultDto {

    private final String sourceConnectionName;
    private final List<Map<String, Object>> targetConnections;
    private final String defaultTargetConnectionUuid;

    @SuppressWarnings("unchecked")
    private ListCopyTargetsResultDto(Map<String, Object> primitives) {
        this.sourceConnectionName = getTrimmedString(primitives.get("sourceConnectionName"));
        this.targetConnections = List.copyOf((List<Map<String, Object>>) primitives.get("targetConnections"));
        this.defaultTargetConnectionUuid = getTrimmedString(primitives.get("defaultTargetConnectionUuid"));
    }

    public static ListCopyTargetsResultDto fromPrimitives(Map<String, Object> primitives) {
        return new ListCopyTargetsResultDto(primitives);
    }

    /**
     * "" si la conexion de origen no existe.
     */
    public String getSourceConnectionName() {
        return sourceConnectionName;
    }

    /**
     * Las conexiones que valen de destino, cada una como toPrimitives() de ConnectionEntity.
     */
    public List<Map<String, Object>> getTargetConnections() {
        return targetConnections;
    }

    /**
     * La que se elige al abrir el dialogo; "" si ninguna.
     */
    public String getDefaultTargetConnectionUuid() {
        return defaultTargetConnectionUuid;
    }
}
