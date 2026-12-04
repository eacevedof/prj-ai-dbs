package modules.explorer.domain.services;

import java.util.List;
import java.util.regex.Pattern;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;

/**
 * "Renombrar BD" sin copiar, donde el motor lo tiene: PostgreSQL ALTER SCHEMA ... RENAME TO (en el arbol la "BD" es
 * un esquema; no hace falta cerrar conexiones); SQL Server ALTER DATABASE ... MODIFY NAME, que necesita la BD en
 * exclusiva: se pasa a master, se echa a las otras sesiones (SINGLE_USER WITH ROLLBACK IMMEDIATE, como al borrarla) y
 * se deja otra vez en MULTI_USER, tambien si el renombrado falla (TRY/CATCH en el servidor). MySQL/MariaDB no tienen
 * RENAME DATABASE (va por volcado y carga, RenameDatabaseService de dbcopy) y en SQLite "main" es un nombre fijo.
 */
public final class DatabaseRenameSqlBuilder {

    // el tope de PostgreSQL (63 bytes); SQL Server admite mas, pero un nombre comun vale para los dos
    private static final Pattern DATABASE_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_$-]{1,63}");

    private final String dbEngine;
    private final SqlDialect sqlDialect;
    private final SqlIdentifierQuoter sqlIdentifierQuoter;
    private final MssqlScriptBuilder mssqlScriptBuilder;

    private DatabaseRenameSqlBuilder(String dbEngine) {
        this.mssqlScriptBuilder = MssqlScriptBuilder.getInstance();
        this.dbEngine = dbEngine;
        this.sqlDialect = SqlDialect.getInstance(dbEngine);
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(dbEngine);
    }

    public static DatabaseRenameSqlBuilder getInstance(String dbEngine) {
        return new DatabaseRenameSqlBuilder(dbEngine);
    }

    public boolean isSupported() {
        return SqlDialect.PGSQL.equals(dbEngine) || SqlDialect.MSSQL.equals(dbEngine);
    }

    public boolean isValidName(String databaseName) {
        return databaseName != null && DATABASE_NAME_PATTERN.matcher(databaseName).matches();
    }

    /**
     * Vacio si el motor no renombra BDs.
     */
    public List<String> getRenameStatements(String databaseName, String newDatabaseName) {
        String quotedName = sqlIdentifierQuoter.getQuoted(databaseName);
        String quotedNewName = sqlIdentifierQuoter.getQuoted(newDatabaseName);
        return switch (dbEngine) {
            case SqlDialect.PGSQL -> List.of("ALTER SCHEMA " + quotedName + " RENAME TO " + quotedNewName);
            case SqlDialect.MSSQL -> List.of(
                sqlDialect.getUseMasterSql(),
                "ALTER DATABASE " + quotedName + " SET SINGLE_USER WITH ROLLBACK IMMEDIATE",
                mssqlScriptBuilder.getGuardedByMultiUser(quotedName, "ALTER DATABASE " + quotedName + " MODIFY NAME = " + quotedNewName),
                "ALTER DATABASE " + quotedNewName + " SET MULTI_USER"
            );
            default -> List.of();
        };
    }
}
