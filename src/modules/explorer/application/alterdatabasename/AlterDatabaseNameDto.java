package modules.explorer.application.alterdatabasename;

import java.util.Map;

import static modules.shared.domain.Primitives.getBool;
import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class AlterDatabaseNameDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;
    private final String newDatabaseName;
    private final boolean isConfirmed;

    private AlterDatabaseNameDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get("connectionUuid"));
        this.sessionKey = getTrimmedString(primitives.get("sessionKey"));
        this.databaseName = getTrimmedString(primitives.get("databaseName"));
        this.newDatabaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.NEW_DATABASE_NAME));
        this.isConfirmed = getBool(primitives.get("isConfirmed"));
    }

    public static AlterDatabaseNameDto fromPrimitives(Map<String, Object> primitives) {
        return new AlterDatabaseNameDto(primitives);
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
