package modules.connections.application.createsqlitefile;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class CreateSqliteFileResultDto {

    private final String sqlitePath;

    private CreateSqliteFileResultDto(Map<String, Object> primitives) {
        this.sqlitePath = getTrimmedString(primitives.get("sqlitePath"));
    }

    public static CreateSqliteFileResultDto fromPrimitives(Map<String, Object> primitives) {
        return new CreateSqliteFileResultDto(primitives);
    }

    /**
     * La ruta absoluta del fichero creado.
     */
    public String getSqlitePath() {
        return sqlitePath;
    }
}
