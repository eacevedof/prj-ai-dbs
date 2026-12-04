package modules.explorer.application.alterdatabasename;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class AlterDatabaseNameResultDto {

    private final String newDatabaseName;
    private final String renameSql;

    private AlterDatabaseNameResultDto(Map<String, Object> primitives) {
        this.newDatabaseName = getTrimmedString(primitives.get(ExplorerKeyEnum.NEW_DATABASE_NAME));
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
