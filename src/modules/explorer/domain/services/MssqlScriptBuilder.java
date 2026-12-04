package modules.explorer.domain.services;

import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;

/**
 * Los trozos de T-SQL que comparten varios builders del explorador (vaciar BD, eliminar tablas, alterar y renombrar BD):
 * lanzar una sentencia dentro de otra BD, soltar claves foraneas y devolver la BD a MULTI_USER pase lo que pase.
 */
public final class MssqlScriptBuilder {

    private static final String DROP_FOREIGN_KEYS_BASE = "DECLARE @sql NVARCHAR(MAX) = N''; "
        + "SELECT @sql = @sql + N'ALTER TABLE ' + QUOTENAME(OBJECT_SCHEMA_NAME(parent_object_id)) + N'.' + QUOTENAME(OBJECT_NAME(parent_object_id)) "
        + "+ N' DROP CONSTRAINT ' + QUOTENAME(name) + N'; ' FROM sys.foreign_keys";
    private static final String EXECUTE_DYNAMIC_SQL = "; EXEC sys.sp_executesql @sql";

    private final SqlIdentifierQuoter sqlIdentifierQuoter;

    private MssqlScriptBuilder() {
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(SqlDialect.MSSQL);
    }

    public static MssqlScriptBuilder getInstance() {
        return new MssqlScriptBuilder();
    }

    /**
     * La sentencia lanzada dentro de esa BD, sin cambiar la BD de la sesion (DROP VIEW, por ejemplo, no admite la BD delante).
     */
    public String getInDatabase(String databaseName, String sql) {
        return "EXEC " + sqlIdentifierQuoter.getQuoted(databaseName) + ".sys.sp_executesql N'" + sql.replace("'", "''") + "'";
    }

    /**
     * Suelta todas las claves foraneas de la BD en la que se lance.
     */
    public String getDropAllForeignKeys() {
        return DROP_FOREIGN_KEYS_BASE + EXECUTE_DYNAMIC_SQL;
    }

    /**
     * Suelta solo las claves foraneas que unen entre si las tablas dadas (en ambos sentidos).
     */
    public String getDropForeignKeysBetween(List<String> tableNames) {
        List<String> objectIds = new ArrayList<>();
        for (String tableName : tableNames) {
            objectIds.add("OBJECT_ID(N'" + sqlIdentifierQuoter.getQuoted("", tableName).replace("'", "''") + "')");
        }
        String objectIdList = String.join(", ", objectIds);
        return DROP_FOREIGN_KEYS_BASE + " WHERE parent_object_id IN (" + objectIdList + ") AND referenced_object_id IN (" + objectIdList + ")"
            + EXECUTE_DYNAMIC_SQL;
    }

    /**
     * La sentencia (ALTER DATABASE ...) que necesita la BD en SINGLE_USER, con la BD devuelta a MULTI_USER si falla.
     */
    public String getGuardedByMultiUser(String quotedDatabaseName, String alterDatabaseSql) {
        return "BEGIN TRY " + alterDatabaseSql + "; END TRY "
            + "BEGIN CATCH ALTER DATABASE " + quotedDatabaseName + " SET MULTI_USER; THROW; END CATCH";
    }
}
