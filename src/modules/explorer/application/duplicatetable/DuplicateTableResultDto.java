package modules.explorer.application.duplicatetable;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class DuplicateTableResultDto {

    private final String copyTableName;

    private DuplicateTableResultDto(Map<String, Object> primitives) {
        this.copyTableName = getTrimmedString(primitives.get(ExplorerKeyEnum.COPY_TABLE_NAME));
    }

    public static DuplicateTableResultDto fromPrimitives(Map<String, Object> primitives) {
        return new DuplicateTableResultDto(primitives);
    }

    public String getCopyTableName() {
        return copyTableName;
    }
}
