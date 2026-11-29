package modules.dbcopy.application.listcopytargetdatabases;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class ListCopyTargetDatabasesDto {

    private final String sourceConnectionUuid;
    private final String sourceDatabase;
    private final String targetConnectionUuid;
    private final String sessionKey;
    private final String typedDatabase;

    /**
     * typedDatabase: lo que hay escrito en la BD destino (una nueva se escribe a mano).
     */
    private ListCopyTargetDatabasesDto(Map<String, Object> primitives) {
        this.sourceConnectionUuid = getTrimmedString(primitives.get("sourceConnectionUuid"));
        this.sourceDatabase = getTrimmedString(primitives.get("sourceDatabase"));
        this.targetConnectionUuid = getTrimmedString(primitives.get("targetConnectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.typedDatabase = getTrimmedString(primitives.get("typedDatabase"));
    }

    public static ListCopyTargetDatabasesDto fromPrimitives(Map<String, Object> primitives) {
        return new ListCopyTargetDatabasesDto(primitives);
    }

    public String getSourceConnectionUuid() {
        return sourceConnectionUuid;
    }

    public String getSourceDatabase() {
        return sourceDatabase;
    }

    public String getTargetConnectionUuid() {
        return targetConnectionUuid;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public String getTypedDatabase() {
        return typedDatabase;
    }
}
