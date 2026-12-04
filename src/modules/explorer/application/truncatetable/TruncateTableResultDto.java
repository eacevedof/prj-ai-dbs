package modules.explorer.application.truncatetable;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

import modules.explorer.domain.enums.ExplorerKeyEnum;

public final class TruncateTableResultDto {

    private final String truncateSql;

    private TruncateTableResultDto(Map<String, Object> primitives) {
        this.truncateSql = getTrimmedString(primitives.get(ExplorerKeyEnum.TRUNCATE_SQL));
    }

    public static TruncateTableResultDto fromPrimitives(Map<String, Object> primitives) {
        return new TruncateTableResultDto(primitives);
    }

    public String getTruncateSql() {
        return truncateSql;
    }
}
