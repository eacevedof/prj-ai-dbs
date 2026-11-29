package modules.connections.domain.exceptions;

import modules.shared.domain.enums.ExceptionEnum;
import modules.shared.domain.exceptions.InterfaceException;

/**
 * Un SQLite local cuyo fichero no existe (al conectar, probar o guardar la conexion). Lleva la ruta para que la UI
 * ofrezca crearlo vacio (CreateSqliteFileService) y repita.
 */
public final class SqliteFileNotFoundException extends RuntimeException implements InterfaceException {

    private final String sqlitePath;

    private SqliteFileNotFoundException(String message, String sqlitePath) {
        super(message);
        this.sqlitePath = sqlitePath;
    }

    /**
     * Se lanza en el sitio: throw SqliteFileNotFoundException.notFoundCustom(...)
     */
    public static SqliteFileNotFoundException notFoundCustom(String message, String sqlitePath) {
        return new SqliteFileNotFoundException(message, sqlitePath);
    }

    public String getSqlitePath() {
        return sqlitePath;
    }

    @Override
    public int getCode() {
        return ExceptionEnum.CODE_NOT_FOUND;
    }
}
