package modules.connections.application.createsqlitefile;

import java.util.Map;

import static modules.shared.domain.Primitives.getTrimmedString;

public final class CreateSqliteFileDto {

    private final String sqlitePath;

    private CreateSqliteFileDto(Map<String, Object> primitives) {
        this.sqlitePath = getTrimmedString(primitives.get("sqlitePath"));
    }

    public static CreateSqliteFileDto fromPrimitives(Map<String, Object> primitives) {
        return new CreateSqliteFileDto(primitives);
    }

    /**
     * La ruta exacta del fichero que no existe (la de la conexion, con o sin extension).
     */
    public String getSqlitePath() {
        return sqlitePath;
    }
}
