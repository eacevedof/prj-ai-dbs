package modules.mongo.application.renamedatabase;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

public final class RenameMongoDatabaseDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String newDatabaseName;
    private final boolean isConfirmed;

    private RenameMongoDatabaseDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.databaseName = getTrimmedString(primitives.get("databaseName"));
        this.newDatabaseName = getTrimmedString(primitives.get("newDatabaseName"));
        this.isConfirmed = getBool(primitives.get("isConfirmed"));
    }

    public static RenameMongoDatabaseDto fromPrimitives(Map<String, Object> primitives) {
        return new RenameMongoDatabaseDto(primitives);
    }

    public String getConnectionUuid() {
        return connectionUuid;
    }

    public String getSessionKey() {
        return sessionKey;
    }

    public String getDatabaseName() {
        return databaseName;
    }

    public String getNewDatabaseName() {
        return newDatabaseName;
    }

    public boolean isConfirmed() {
        return isConfirmed;
    }
}
