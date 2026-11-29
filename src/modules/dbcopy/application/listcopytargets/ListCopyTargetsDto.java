package modules.dbcopy.application.listcopytargets;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class ListCopyTargetsDto {

    private final String sourceConnectionUuid;
    private final String preferredTargetConnectionUuid;
    private final boolean isOpenConnectionsOnly;
    private final List<String> openConnectionUuids;

    /**
     * openConnectionUuids: las conexiones abiertas en la ventana; sin la clave (o null), vale cualquiera.
     */
    private ListCopyTargetsDto(Map<String, Object> primitives) {
        this.sourceConnectionUuid = getTrimmedString(primitives.get("sourceConnectionUuid"));
        this.preferredTargetConnectionUuid = getTrimmedString(primitives.get("preferredTargetConnectionUuid"));
        Object openUuids = primitives.get("openConnectionUuids");
        this.isOpenConnectionsOnly = openUuids != null;
        List<String> uuids = new ArrayList<>();
        if (openUuids instanceof Iterable<?> items) {
            for (Object item : items) uuids.add(getTrimmedString(item));
        }
        this.openConnectionUuids = List.copyOf(uuids);
    }

    public static ListCopyTargetsDto fromPrimitives(Map<String, Object> primitives) {
        return new ListCopyTargetsDto(primitives);
    }

    public String getSourceConnectionUuid() {
        return sourceConnectionUuid;
    }

    public String getPreferredTargetConnectionUuid() {
        return preferredTargetConnectionUuid;
    }

    public boolean isOpenConnectionsOnly() {
        return isOpenConnectionsOnly;
    }

    public List<String> getOpenConnectionUuids() {
        return openConnectionUuids;
    }
}
