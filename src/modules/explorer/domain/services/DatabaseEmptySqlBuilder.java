package modules.explorer.domain.services;

import java.util.ArrayList;
import java.util.List;

import modules.shared.domain.services.SqlDialect;
import modules.shared.domain.services.SqlIdentifierQuoter;

/**
 * "Vaciar BD" del arbol: borra todas las vistas y tablas de la BD (el esquema en PostgreSQL) y deja la BD. Primero las
 * vistas y despues las tablas, sin que las FK entre ellas estorben: MySQL/MariaDB apaga FOREIGN_KEY_CHECKS mientras
 * dura (como mysqldump) y lo vuelve a encender con getRestoreStatements, que se lanza aunque un DROP falle; PostgreSQL usa CASCADE; SQL Server suelta antes todas las FK de la BD (el orden del DROP no
 * las salva) y, como DROP VIEW no admite el nombre de la BD delante, lo lanza dentro de ella con sp_executesql; SQLite,
 * una sentencia por objeto.
 */
public final class DatabaseEmptySqlBuilder {

    private static final String MYSQL_FOREIGN_KEYS_OFF = "SET FOREIGN_KEY_CHECKS = 0";
    private static final String MYSQL_FOREIGN_KEYS_ON = "SET FOREIGN_KEY_CHECKS = 1";

    private final String dbEngine;
    private final SqlIdentifierQuoter sqlIdentifierQuoter;
    private final MssqlScriptBuilder mssqlScriptBuilder;

    private DatabaseEmptySqlBuilder(String dbEngine) {
        this.dbEngine = dbEngine;
        this.sqlIdentifierQuoter = SqlIdentifierQuoter.getInstance(dbEngine);
        this.mssqlScriptBuilder = MssqlScriptBuilder.getInstance();
    }

    public static DatabaseEmptySqlBuilder getInstance(String dbEngine) {
        return new DatabaseEmptySqlBuilder(dbEngine);
    }

    /**
     * Vacio si la BD no tiene tablas ni vistas. PostgreSQL necesita saber cuales de las tablas son foraneas y cuales de
     * las vistas son materializadas (cada una tiene su DROP); estan incluidas en tableNames y viewNames.
     */
    public List<String> getEmptyStatements(String databaseName, List<String> tableNames, List<String> viewNames,
                                           List<String> foreignTableNames, List<String> materializedViewNames) {
        if (tableNames.isEmpty() && viewNames.isEmpty()) return List.of();
        return switch (dbEngine) {
            case SqlDialect.MYSQL -> getMysqlStatements(databaseName, tableNames, viewNames);
            case SqlDialect.PGSQL -> getPgsqlStatements(databaseName, tableNames, viewNames, foreignTableNames, materializedViewNames);
            case SqlDialect.MSSQL -> getMssqlStatements(databaseName, tableNames, viewNames);
            default -> getOneByOneStatements(databaseName, tableNames, viewNames);
        };
    }

    /**
     * Lo que deja la sesion como estaba y se lanza siempre al final, falle o no el vaciado: en MySQL/MariaDB volver a
     * encender FOREIGN_KEY_CHECKS. Vacio si no hay nada que vaciar o el motor no toca la sesion.
     */
    public List<String> getRestoreStatements(List<String> tableNames, List<String> viewNames) {
        if (tableNames.isEmpty() && viewNames.isEmpty()) return List.of();
        if (!SqlDialect.MYSQL.equals(dbEngine)) return List.of();
        return List.of(MYSQL_FOREIGN_KEYS_ON);
    }

    private List<String> getMysqlStatements(String databaseName, List<String> tableNames, List<String> viewNames) {
        List<String> statements = new ArrayList<>();
        statements.add(MYSQL_FOREIGN_KEYS_OFF);
        if (!viewNames.isEmpty()) statements.add("DROP VIEW " + getQuotedNames(databaseName, viewNames));
        if (!tableNames.isEmpty()) statements.add("DROP TABLE " + getQuotedNames(databaseName, tableNames));
        return statements;
    }

    private List<String> getPgsqlStatements(String databaseName, List<String> tableNames, List<String> viewNames,
                                            List<String> foreignTableNames, List<String> materializedViewNames) {
        List<String> plainViewNames = new ArrayList<>(viewNames);
        plainViewNames.removeAll(materializedViewNames);
        List<String> plainTableNames = new ArrayList<>(tableNames);
        plainTableNames.removeAll(foreignTableNames);
        List<String> statements = new ArrayList<>();
        if (!plainViewNames.isEmpty()) statements.add("DROP VIEW " + getQuotedNames(databaseName, plainViewNames) + " CASCADE");
        if (!materializedViewNames.isEmpty()) statements.add("DROP MATERIALIZED VIEW " + getQuotedNames(databaseName, materializedViewNames) + " CASCADE");
        if (!foreignTableNames.isEmpty()) statements.add("DROP FOREIGN TABLE " + getQuotedNames(databaseName, foreignTableNames) + " CASCADE");
        if (!plainTableNames.isEmpty()) statements.add("DROP TABLE " + getQuotedNames(databaseName, plainTableNames) + " CASCADE");
        return statements;
    }

    private List<String> getMssqlStatements(String databaseName, List<String> tableNames, List<String> viewNames) {
        List<String> statements = new ArrayList<>();
        if (!viewNames.isEmpty()) statements.add(mssqlScriptBuilder.getInDatabase(databaseName, "DROP VIEW " + getQuotedNames("", viewNames)));
        if (!tableNames.isEmpty()) {
            statements.add(mssqlScriptBuilder.getInDatabase(databaseName, mssqlScriptBuilder.getDropAllForeignKeys()));
            statements.add("DROP TABLE " + getQuotedNames(databaseName, tableNames));
        }
        return statements;
    }

    private List<String> getOneByOneStatements(String databaseName, List<String> tableNames, List<String> viewNames) {
        List<String> statements = new ArrayList<>();
        for (String viewName : viewNames) statements.add("DROP VIEW " + sqlIdentifierQuoter.getQuoted(databaseName, viewName));
        for (String tableName : tableNames) statements.add("DROP TABLE " + sqlIdentifierQuoter.getQuoted(databaseName, tableName));
        return statements;
    }

    private String getQuotedNames(String databaseName, List<String> objectNames) {
        List<String> quotedNames = new ArrayList<>();
        for (String objectName : objectNames) quotedNames.add(sqlIdentifierQuoter.getQuoted(databaseName, objectName));
        return String.join(", ", quotedNames);
    }
}
