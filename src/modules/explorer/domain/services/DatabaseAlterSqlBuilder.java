package modules.explorer.domain.services;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;
import modules.shared.domain.services.SqlLiteralQuoter;
import modules.shared.domain.services.SystemDatabaseDetector;

import static core.config.Global.__;

import modules.explorer.domain.enums.ExplorerMessageEnum;
import modules.explorer.domain.entities.DatabaseOptionsEntity;
import modules.explorer.domain.exceptions.ExplorerException;

/**
 * El "Alter Database" de cada motor, solo con lo que cambia.
 * <p>
 * MySQL/MariaDB: un solo ALTER DATABASE. READ ONLY = 0 va el primero (una BD de solo lectura no deja cambiar nada mas
 * si no se quita en la misma sentencia) y READ ONLY = 1 el ultimo. Juego de caracteres y cotejamiento van juntos y
 * solo cambian los valores por defecto de las tablas nuevas.
 * <p>
 * PostgreSQL (la "BD" es un esquema): ALTER SCHEMA ... OWNER TO y COMMENT ON SCHEMA.
 * <p>
 * SQL Server: READ_WRITE antes y READ_ONLY despues del resto, echando a las otras sesiones (WITH ROLLBACK IMMEDIATE);
 * el cotejamiento necesita la BD para el solo (SINGLE_USER) y, pase lo que pase, vuelve a MULTI_USER. SQLite no tiene
 * opciones de BD.
 */
public final class DatabaseAlterSqlBuilder {

    private static final Pattern NAME_PATTERN = Pattern.compile("[A-Za-z0-9_]*");

    private final String dbEngine;
    private final SqlDialect sqlDialect;
    private final SqlIdentifierQuoter sqlIdentifierQuoter;
    private final SqlLiteralQuoter sqlLiteralQuoter;
    private final MssqlScriptBuilder mssqlScriptBuilder;

    private DatabaseAlterSqlBuilder(String dbEngine) {
        this.mssqlScriptBuilder = MssqlScriptBuilder.getInstance();
        this.dbEngine = dbEngine;
        this.sqlDialect = SqlDialect.getInstance(dbEngine);
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(dbEngine);
        this.sqlLiteralQuoter = SqlLiteralQuoter.getInstance(dbEngine);
    }

    public static DatabaseAlterSqlBuilder getInstance(String dbEngine) {
        return new DatabaseAlterSqlBuilder(dbEngine);
    }

    public boolean isSupported() {
        return SqlDialect.SERVER_ENGINES.contains(dbEngine);
    }

    /**
     * En PostgreSQL y SQL Server las BD de sistema no se alteran desde aqui; en MySQL/MariaDB si (solo cambian los
     * valores por defecto de las tablas nuevas).
     */
    public boolean isAlterableDatabase(String databaseName) {
        return SqlDialect.MYSQL.equals(dbEngine) || !SystemDatabaseDetector.getInstance(dbEngine).isSystemDatabase(databaseName);
    }

    /**
     * Lo que impide guardar: un juego o un cotejamiento que no son nombres (no se entrecomillan en el ALTER).
     */
    public List<String> getInvalidNames(DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        List<String> invalidNames = new ArrayList<>();
        if (!NAME_PATTERN.matcher(editedDatabaseOptionsEntity.characterSet()).matches()) invalidNames.add(editedDatabaseOptionsEntity.characterSet());
        if (!NAME_PATTERN.matcher(editedDatabaseOptionsEntity.collation()).matches()) invalidNames.add(editedDatabaseOptionsEntity.collation());
        return invalidNames;
    }

    /**
     * Las sentencias separadas por ";"; vacio si no cambia nada.
     */
    public String getAlterSql(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        return String.join(SqlDialect.STATEMENTS_SEPARATOR, getAlterStatements(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity));
    }

    /**
     * Vacio si no cambia nada o el motor no altera BDs.
     *
     * @throws ExplorerException 400 si el juego de caracteres o el cotejamiento no son nombres (no se entrecomillan en el ALTER)
     */
    public List<String> getAlterStatements(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        List<String> invalidNames = getInvalidNames(editedDatabaseOptionsEntity);
        if (!invalidNames.isEmpty()) {
            throw ExplorerException.badRequestCustom(__(ExplorerMessageEnum.WRONG_CHARSET_OR_COLLATION_X, String.join(", ", invalidNames)));
        }
        return switch (dbEngine) {
            case SqlDialect.MYSQL -> getMysqlStatements(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
            case SqlDialect.PGSQL -> getPgsqlStatements(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
            case SqlDialect.MSSQL -> getMssqlStatements(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
            default -> List.of();
        };
    }

    private List<String> getMysqlStatements(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        List<String> options = new ArrayList<>();
        boolean isReadOnlyChanged = isReadOnlyChanged(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
        if (isReadOnlyChanged && !editedDatabaseOptionsEntity.isReadOnly()) options.add("READ ONLY = 0");
        boolean isCharsetChanged = !Objects.equals(originalDatabaseOptionsEntity.characterSet(), editedDatabaseOptionsEntity.characterSet())
            || !Objects.equals(originalDatabaseOptionsEntity.collation(), editedDatabaseOptionsEntity.collation());
        if (isCharsetChanged && !editedDatabaseOptionsEntity.characterSet().isEmpty()) options.add("CHARACTER SET = " + editedDatabaseOptionsEntity.characterSet());
        if (isCharsetChanged && !editedDatabaseOptionsEntity.collation().isEmpty()) options.add("COLLATE = " + editedDatabaseOptionsEntity.collation());
        if (originalDatabaseOptionsEntity.isEncryptionSupported() && originalDatabaseOptionsEntity.isEncrypted() != editedDatabaseOptionsEntity.isEncrypted()) {
            options.add("ENCRYPTION = " + (editedDatabaseOptionsEntity.isEncrypted() ? "'Y'" : "'N'"));
        }
        if (isCommentChanged(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity)) options.add("COMMENT = " + sqlLiteralQuoter.getLiteral(editedDatabaseOptionsEntity.comment()));
        if (isReadOnlyChanged && editedDatabaseOptionsEntity.isReadOnly()) options.add("READ ONLY = 1");
        if (options.isEmpty()) return List.of();
        return List.of("ALTER DATABASE " + sqlIdentifierQuoter.getQuoted(originalDatabaseOptionsEntity.databaseName()) + " " + String.join(" ", options));
    }

    private List<String> getPgsqlStatements(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        List<String> statements = new ArrayList<>();
        String quotedName = sqlIdentifierQuoter.getQuoted(originalDatabaseOptionsEntity.databaseName());
        if (originalDatabaseOptionsEntity.isOwnerSupported() && !editedDatabaseOptionsEntity.owner().isEmpty() && !Objects.equals(originalDatabaseOptionsEntity.owner(), editedDatabaseOptionsEntity.owner())) {
            statements.add("ALTER SCHEMA " + quotedName + " OWNER TO " + sqlIdentifierQuoter.getQuoted(editedDatabaseOptionsEntity.owner()));
        }
        if (isCommentChanged(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity)) {
            statements.add("COMMENT ON SCHEMA " + quotedName + " IS " + (editedDatabaseOptionsEntity.comment().isEmpty() ? "NULL" : sqlLiteralQuoter.getLiteral(editedDatabaseOptionsEntity.comment())));
        }
        return statements;
    }

    private List<String> getMssqlStatements(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        List<String> statements = new ArrayList<>();
        String quotedName = sqlIdentifierQuoter.getQuoted(originalDatabaseOptionsEntity.databaseName());
        boolean isReadOnlyChanged = isReadOnlyChanged(originalDatabaseOptionsEntity, editedDatabaseOptionsEntity);
        if (isReadOnlyChanged && !editedDatabaseOptionsEntity.isReadOnly()) statements.add("ALTER DATABASE " + quotedName + " SET READ_WRITE WITH ROLLBACK IMMEDIATE");
        if (originalDatabaseOptionsEntity.isCollationSupported() && !editedDatabaseOptionsEntity.collation().isEmpty() && !Objects.equals(originalDatabaseOptionsEntity.collation(), editedDatabaseOptionsEntity.collation())) {
            statements.add(sqlDialect.getUseMasterSql());
            statements.add("ALTER DATABASE " + quotedName + " SET SINGLE_USER WITH ROLLBACK IMMEDIATE");
            statements.add(mssqlScriptBuilder.getGuardedByMultiUser(quotedName, "ALTER DATABASE " + quotedName + " COLLATE " + editedDatabaseOptionsEntity.collation()));
            statements.add("ALTER DATABASE " + quotedName + " SET MULTI_USER");
        }
        if (isReadOnlyChanged && editedDatabaseOptionsEntity.isReadOnly()) statements.add("ALTER DATABASE " + quotedName + " SET READ_ONLY WITH ROLLBACK IMMEDIATE");
        return statements;
    }

    private boolean isReadOnlyChanged(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        return originalDatabaseOptionsEntity.isReadOnlySupported() && originalDatabaseOptionsEntity.isReadOnly() != editedDatabaseOptionsEntity.isReadOnly();
    }

    private boolean isCommentChanged(DatabaseOptionsEntity originalDatabaseOptionsEntity, DatabaseOptionsEntity editedDatabaseOptionsEntity) {
        return originalDatabaseOptionsEntity.isCommentSupported() && !Objects.equals(originalDatabaseOptionsEntity.comment(), editedDatabaseOptionsEntity.comment());
    }
}
