package modules.explorer.application.alterdatabasename;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class AlterDatabaseNameResultDto {

    private final String newDatabaseName;
    private final String renameSql;

    private AlterDatabaseNameResultDto(Map<String, Object> primitives) {
        this.newDatabaseName = getTrimmedString(primitives.get("newDatabaseName"));
        this.renameSql = getTrimmedString(primitives.get("renameSql"));
    }

    public static AlterDatabaseNameResultDto fromPrimitives(Map<String, Object> primitives) {
        return new AlterDatabaseNameResultDto(primitives);
    }

    public String getNewDatabaseName() {
        return newDatabaseName;
    }

    public String getRenameSql() {
        return renameSql;
    }
}
