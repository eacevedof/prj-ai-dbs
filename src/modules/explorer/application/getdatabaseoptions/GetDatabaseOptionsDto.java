package modules.explorer.application.getdatabaseoptions;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class GetDatabaseOptionsDto {

    private final String connectionUuid;
    private final String sessionKey;
    private final String databaseName;

    private GetDatabaseOptionsDto(Map<String, Object> primitives) {
        this.connectionUuid = getTrimmedString(primitives.get(ExplorerKeyEnum.CONNECTION_UUID));
        this.sessionKey = getTrimmedString(primitives.get(ExplorerKeyEnum.SESSION_KEY));
        this.databaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.DB_NAME));
    }

    public static GetDatabaseOptionsDto fromPrimitives(Map<String, Object> primitives) {
        return new GetDatabaseOptionsDto(primitives);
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
}
